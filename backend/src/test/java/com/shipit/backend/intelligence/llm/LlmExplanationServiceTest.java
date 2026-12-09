package com.shipit.backend.intelligence.llm;

import com.shipit.backend.intelligence.config.IntelligenceProperties;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.dto.DiagnosisEvidence;
import com.shipit.backend.intelligence.dto.LlmExplanation;
import com.shipit.backend.intelligence.model.ConfidenceLevel;
import com.shipit.backend.intelligence.model.FailureCategory;
import com.shipit.backend.log.config.LogProperties;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.entity.DeploymentStage;
import com.shipit.backend.log.security.LogRedactor;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class LlmExplanationServiceTest {

    private IntelligenceProperties properties;
    private LogRedactor logRedactor;
    private LlmExplanationService service;
    private DeploymentDiagnosisResponse baseline;

    @BeforeEach
    void setUp() {
        properties = new IntelligenceProperties();
        logRedactor = new LogRedactor(new LogProperties());
        service = new LlmExplanationService(
                properties,
                logRedactor,
                HttpClient.newHttpClient(),
                new ObjectMapper()
        );

        baseline = DeploymentDiagnosisResponse.builder()
                .deploymentId(UUID.randomUUID())
                .failureDetected(true)
                .category(FailureCategory.DATABASE_CONNECTIVITY)
                .confidence(ConfidenceLevel.HIGH)
                .failureStage("STARTING")
                .title("Database connection failed")
                .confirmedFacts(List.of("Container failed during STARTING."))
                .evidence(List.of(DiagnosisEvidence.builder()
                        .sequenceNumber(12)
                        .stage("STARTING")
                        .line("Connection refused to postgres:5432")
                        .build()))
                .build();
    }

    @Test
    @DisplayName("Should return DISABLED metadata when optional LLM is disabled")
    void shouldReturnDisabledWhenMasterSwitchOff() {
        properties.setEnabled(false);

        LlmExplanation result = service.explain(baseline, List.of());

        assertThat(result).isNotNull();
        assertThat(result.getStatus()).isEqualTo("DISABLED");
        assertThat(result.getNote()).contains("INTELLIGENCE_LLM_ENABLED=true");
    }

    @Test
    @DisplayName("Should return UNAVAILABLE when non-local LLM URL has no API key")
    void shouldRequireApiKeyForNonLocalEndpoint() {
        properties.setEnabled(true);
        properties.setApiUrl("https://api.openai.com/v1/chat/completions");
        properties.setApiKey("");

        LlmExplanation result = service.explain(baseline, List.of());

        assertThat(result).isNotNull();
        assertThat(result.getStatus()).isEqualTo("UNAVAILABLE");
        assertThat(result.getNote()).contains("API key is required");
    }

    @Test
    @DisplayName("Should call OpenAI-compatible endpoint, redact secrets, and parse fenced JSON response")
    void shouldCallEndpointAndParseStructuredJson() throws Exception {
        AtomicReference<String> capturedRequest = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/v1/chat/completions", exchange -> {
                capturedRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                String body = """
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "```json\\n{\\"narrative\\":\\"PostgreSQL on port 5432 rejected the container connection.\\",\\"actionableSteps\\":[\\"Verify DB_URL points to the live database host.\\",\\"Confirm Postgres accepts TCP connections.\\"]}\\n```"
                              }
                            }
                          ]
                        }
                        """;
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();

            properties.setEnabled(true);
            properties.setProvider("ollama");
            properties.setModel("llama3.2");
            properties.setApiUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");

            DeploymentLog rawSecretLog = DeploymentLog.builder()
                    .sequenceNumber(1)
                    .stage(DeploymentStage.CLONING)
                    .message("Clone token https://x-access-token:ghp_secretToken1234567890@github.com/org/repo.git")
                    .build();

            LlmExplanation result = service.explain(baseline, List.of(rawSecretLog));

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo("GENERATED");
            assertThat(result.getNarrative()).isEqualTo("PostgreSQL on port 5432 rejected the container connection.");
            assertThat(result.getActionableSteps()).containsExactly(
                    "Verify DB_URL points to the live database host.",
                    "Confirm Postgres accepts TCP connections."
            );
            assertThat(capturedRequest.get()).doesNotContain("ghp_secretToken1234567890");
            assertThat(capturedRequest.get()).contains("DATABASE_CONNECTIVITY");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should fallback safely to UNAVAILABLE when provider returns HTTP 500")
    void shouldFallbackOnHttpError() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/v1/chat/completions", exchange -> {
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
            });
            server.start();

            properties.setEnabled(true);
            properties.setApiUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");

            LlmExplanation result = service.explain(baseline, List.of());

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo("UNAVAILABLE");
            assertThat(result.getNote()).contains("HTTP 500");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should call native Gemini generateContent endpoint with x-goog-api-key header")
    void shouldCallGeminiNativeEndpointAndParseCandidates() throws Exception {
        AtomicReference<String> capturedHeader = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
                capturedHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
                String body = """
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {
                                    "text": "{\\"narrative\\":\\"Container could not connect to Postgres.\\",\\"actionableSteps\\":[\\"Check DB_URL host.\\"]}"
                                  }
                                ]
                              }
                            }
                          ]
                        }
                        """;
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();

            properties.setEnabled(true);
            properties.setProvider("gemini");
            properties.setModel("gemini-2.5-flash");
            properties.setApiKey("AQ.testKey123");
            properties.setApiUrl("http://127.0.0.1:" + server.getAddress().getPort()
                    + "/v1beta/models/gemini-2.5-flash:generateContent");

            LlmExplanation result = service.explain(baseline, List.of());

            assertThat(result).isNotNull();
            assertThat(capturedHeader.get()).isEqualTo("AQ.testKey123");
            assertThat(result.getStatus()).isEqualTo("GENERATED");
            assertThat(result.getNarrative()).isEqualTo("Container could not connect to Postgres.");
            assertThat(result.getActionableSteps()).containsExactly("Check DB_URL host.");
        } finally {
            server.stop(0);
        }
    }
}
