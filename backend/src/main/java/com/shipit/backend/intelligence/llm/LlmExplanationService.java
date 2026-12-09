package com.shipit.backend.intelligence.llm;

import com.shipit.backend.intelligence.config.IntelligenceProperties;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.dto.DiagnosisEvidence;
import com.shipit.backend.intelligence.dto.LlmExplanation;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.security.LogRedactor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Optional, strictly fail-safe LLM explanation layer on top of ShipIt's
 * deterministic rule-based Deployment Doctor. Supports native Gemini REST
 * (compatible with both AIza and AQ. keys), local Ollama, and any
 * OpenAI-compatible chat completion API without altering deterministic facts.
 */
@Slf4j
@Service
public class LlmExplanationService {

    private static final String STATUS_GENERATED = "GENERATED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String STATUS_UNAVAILABLE = "UNAVAILABLE";
    private static final String SYSTEM_INSTRUCTION =
            "You are ShipIt Deployment Doctor. Explain deployment failures concisely using ONLY the provided deterministic facts and redacted logs. " +
                    "Never invent log lines or unseen file paths. Reply strictly as JSON with keys \"narrative\" (string) and \"actionableSteps\" (array of strings).";

    private final IntelligenceProperties properties;
    private final LogRedactor logRedactor;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public LlmExplanationService(IntelligenceProperties properties, LogRedactor logRedactor) {
        this(
                properties,
                logRedactor,
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .build(),
                new ObjectMapper()
        );
    }

    public LlmExplanationService(
            IntelligenceProperties properties,
            LogRedactor logRedactor,
            HttpClient httpClient,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.logRedactor = logRedactor;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    public LlmExplanation explain(DeploymentDiagnosisResponse baseline, List<DeploymentLog> logs) {
        if (baseline == null || !baseline.isFailureDetected()) {
            return null;
        }

        if (properties == null || !properties.isEnabled()) {
            return LlmExplanation.builder()
                    .status(STATUS_DISABLED)
                    .provider(properties != null ? properties.getProvider() : "ollama")
                    .model(properties != null ? properties.getModel() : "llama3.2")
                    .note("Optional AI layer is disabled. Set INTELLIGENCE_LLM_ENABLED=true (e.g. local Ollama or an OpenAI-compatible API) to enable AI explanations.")
                    .actionableSteps(List.of())
                    .generatedAt(Instant.now())
                    .build();
        }

        String apiUrl = properties.getApiUrl();
        if (apiUrl == null || apiUrl.isBlank()) {
            return unavailable("LLM endpoint URL is not configured (set INTELLIGENCE_LLM_API_URL).");
        }

        boolean isLocalEndpoint = apiUrl.contains("localhost") || apiUrl.contains("127.0.0.1");
        if (!isLocalEndpoint && (properties.getApiKey() == null || properties.getApiKey().isBlank())) {
            return unavailable("API key is required for external LLM endpoint (set INTELLIGENCE_LLM_API_KEY).");
        }

        try {
            String prompt = buildGroundedPrompt(baseline, logs);
            int timeoutSeconds = Math.max(3, properties.getTimeoutSeconds());

            boolean useGeminiNative = shouldUseGeminiNativeProtocol(apiUrl);
            String targetUrl = useGeminiNative ? resolveGeminiNativeUrl(apiUrl) : apiUrl.trim();
            String requestBody = useGeminiNative
                    ? buildGeminiRequestBody(prompt)
                    : buildOpenAiRequestBody(prompt);

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody));

            String trimmedKey = properties.getApiKey() != null ? properties.getApiKey().trim() : "";
            if (!trimmedKey.isEmpty()) {
                if (useGeminiNative) {
                    builder.header("x-goog-api-key", trimmedKey);
                } else {
                    builder.header("Authorization", "Bearer " + trimmedKey);
                }
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String upstreamDetail = extractErrorMessage(response.body());
                log.warn("LLM explanation endpoint returned HTTP {} ({}): {}",
                        response.statusCode(), targetUrl, upstreamDetail);
                String note = upstreamDetail != null
                        ? String.format("LLM provider returned HTTP %d (%s); showing deterministic diagnosis.",
                        response.statusCode(), upstreamDetail)
                        : String.format("LLM provider returned HTTP %d; showing deterministic diagnosis.",
                        response.statusCode());
                return unavailable(note);
            }

            return parseCompletionResponse(response.body(), useGeminiNative);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("LLM explanation request interrupted");
            return unavailable("AI explanation request was interrupted; deterministic diagnosis remains complete.");
        } catch (Exception ex) {
            log.warn("Optional LLM explanation failed safely: {}", ex.getMessage());
            return unavailable("AI provider unreachable (" + ex.getClass().getSimpleName() + "); deterministic diagnosis remains active.");
        }
    }

    private boolean shouldUseGeminiNativeProtocol(String apiUrl) {
        String provider = properties.getProvider() != null
                ? properties.getProvider().trim().toLowerCase(Locale.ROOT)
                : "";
        return "gemini".equals(provider)
                || apiUrl.contains("generativelanguage.googleapis.com")
                || apiUrl.contains(":generateContent");
    }

    private String resolveGeminiNativeUrl(String configuredUrl) {
        String trimmed = configuredUrl.trim();
        if (trimmed.contains(":generateContent")) {
            return trimmed;
        }
        String model = (properties.getModel() != null && !properties.getModel().isBlank())
                ? properties.getModel().trim()
                : "gemini-3.5-flash-lite";
        return "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
    }

    private String buildOpenAiRequestBody(String prompt) {
        Map<String, Object> payload = Map.of(
                "model", properties.getModel(),
                "temperature", 0.1,
                "max_tokens", properties.getMaxTokens(),
                "messages", List.of(
                        Map.of("role", "system", "content", SYSTEM_INSTRUCTION),
                        Map.of("role", "user", "content", prompt)
                )
        );
        return objectMapper.writeValueAsString(payload);
    }

    private String buildGeminiRequestBody(String prompt) {
        Map<String, Object> payload = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", SYSTEM_INSTRUCTION))
                ),
                "contents", List.of(
                        Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))
                ),
                "generationConfig", Map.of(
                        "temperature", 0.1,
                        "maxOutputTokens", properties.getMaxTokens(),
                        "responseMimeType", "application/json"
                )
        );
        return objectMapper.writeValueAsString(payload);
    }

    private LlmExplanation parseCompletionResponse(String rawBody, boolean geminiNative) {
        JsonNode root = objectMapper.readTree(rawBody);
        JsonNode contentNode = geminiNative
                ? root.path("candidates").path(0).path("content").path("parts").path(0).path("text")
                : root.path("choices").path(0).path("message").path("content");

        if (contentNode.isMissingNode() || contentNode.asString("").isBlank()) {
            return unavailable("LLM response did not include completion text.");
        }

        String content = stripMarkdownJsonFence(contentNode.asString("").trim());
        String narrative = content;
        List<String> steps = new ArrayList<>();

        try {
            JsonNode parsed = objectMapper.readTree(content);
            if (parsed.isObject()) {
                if (parsed.has("narrative")) {
                    narrative = parsed.get("narrative").asString("").trim();
                }
                if (parsed.has("actionableSteps") && parsed.get("actionableSteps").isArray()) {
                    for (JsonNode step : parsed.get("actionableSteps")) {
                        String text = step.asString("").trim();
                        if (!text.isEmpty()) {
                            steps.add(text);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Model returned plain prose instead of JSON; return it cleanly as narrative
        }

        return LlmExplanation.builder()
                .status(STATUS_GENERATED)
                .provider(properties.getProvider())
                .model(properties.getModel())
                .narrative(narrative)
                .actionableSteps(steps)
                .generatedAt(Instant.now())
                .build();
    }

    private String extractErrorMessage(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String msg = root.path("error").path("message").asString("");
            if (!msg.isBlank()) {
                return msg.length() > 160 ? msg.substring(0, 160) : msg;
            }
        } catch (Exception ignored) {
            // Non-JSON upstream error body
        }
        return null;
    }

    private String buildGroundedPrompt(DeploymentDiagnosisResponse baseline, List<DeploymentLog> logs) {
        StringBuilder sb = new StringBuilder();
        sb.append("Deterministic Category: ").append(baseline.getCategory()).append('\n');
        sb.append("Confidence: ").append(baseline.getConfidence()).append('\n');
        sb.append("Failure Stage: ").append(baseline.getFailureStage()).append('\n');
        sb.append("Title: ").append(baseline.getTitle()).append('\n');

        if (baseline.getConfirmedFacts() != null && !baseline.getConfirmedFacts().isEmpty()) {
            sb.append("\nConfirmed Facts:\n");
            for (String fact : baseline.getConfirmedFacts()) {
                sb.append("- ").append(fact).append('\n');
            }
        }

        if (baseline.getEvidence() != null && !baseline.getEvidence().isEmpty()) {
            sb.append("\nMatched Log Evidence:\n");
            for (DiagnosisEvidence ev : baseline.getEvidence()) {
                sb.append("- [").append(ev.getStage()).append("] ").append(sanitize(ev.getLine())).append('\n');
            }
        }

        if (logs != null && !logs.isEmpty()) {
            int maxTail = Math.max(5, properties.getMaxLogTailLines());
            int start = Math.max(0, logs.size() - maxTail);
            sb.append("\nRecent Log Tail (redacted):\n");
            for (int i = start; i < logs.size(); i++) {
                DeploymentLog entry = logs.get(i);
                sb.append('#').append(entry.getSequenceNumber())
                        .append(" [").append(entry.getStage()).append("] ")
                        .append(sanitize(entry.getMessage()))
                        .append('\n');
            }
        }

        return sb.toString();
    }

    private String sanitize(String line) {
        if (line == null) {
            return "";
        }
        return logRedactor != null ? logRedactor.redact(line, List.of()) : line;
    }

    private String stripMarkdownJsonFence(String text) {
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline > 0) {
                text = text.substring(firstNewline + 1);
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        return text.trim();
    }

    private LlmExplanation unavailable(String note) {
        return LlmExplanation.builder()
                .status(STATUS_UNAVAILABLE)
                .provider(properties != null ? properties.getProvider() : "ollama")
                .model(properties != null ? properties.getModel() : "llama3.2")
                .note(note)
                .actionableSteps(List.of())
                .generatedAt(Instant.now())
                .build();
    }
}
