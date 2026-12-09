package com.shipit.backend.intelligence.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Optional configuration for the LLM-based Deployment Doctor explanation layer.
 * Disabled by default so ShipIt remains 100% functional without external paid APIs.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "shipit.intelligence.llm")
public class IntelligenceProperties {

    /**
     * Master switch for optional LLM explanations.
     */
    private boolean enabled = false;

    /**
     * When true (and enabled=true), automatically enrich diagnoses without requiring ?includeAi=true.
     */
    private boolean autoEnhance = false;

    /**
     * Provider label displayed in diagnostics metadata (e.g. ollama, openai, gemini, groq).
     */
    private String provider = "ollama";

    /**
     * OpenAI-compatible chat completions endpoint (defaults to local Ollama).
     */
    private String apiUrl = "http://localhost:11434/v1/chat/completions";

    /**
     * Optional API key (not needed for local Ollama; required for hosted OpenAI-compatible endpoints).
     */
    private String apiKey = "";

    /**
     * Model identifier passed in the chat completion request.
     */
    private String model = "llama3.2";

    /**
     * HTTP request timeout in seconds for LLM inference calls.
     */
    private int timeoutSeconds = 20;

    /**
     * Maximum trailing persisted log lines sent for contextual summarization.
     */
    private int maxLogTailLines = 35;

    /**
     * Maximum completion tokens requested from the model.
     */
    private int maxTokens = 1200;
}
