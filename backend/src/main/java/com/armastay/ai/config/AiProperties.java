package com.armastay.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    private OpenAi openai = new OpenAi();
    private Intent intent = new Intent();
    private int maxTokens = 220;
    /** Structured extraction needs room for every field (and for reasoning models' thinking). */
    private int structuredMaxTokens = 800;
    private double temperature = 0.2;
    private int connectTimeoutMs = 10000;
    private int readTimeoutMs = 25000;
    private int maxToolRounds = 2;
    private ResponseLanguageMode responseLanguageMode = ResponseLanguageMode.AUTO;
    private double defaultMinAvgRating = 4.0;

    @Data
    public static class Intent {
        /** regex | structured | hybrid, see IntentMode. */
        private String mode = "hybrid";
    }

    @Data
    public static class OpenAi {
        private String apiKey = "ollama";
        private String baseUrl = "http://127.0.0.1:11434/v1";
        private String model = "qwen2.5:3b";
        private String chatCompletionsPath = "/chat/completions";
        /** low | medium | high. Blank keeps the provider default (Ollama ignores this). */
        private String reasoningEffort;
    }

    public boolean isConfigured() {
        return openai != null
                && openai.getApiKey() != null
                && !openai.getApiKey().isBlank();
    }

    public String getChatCompletionsUrl() {
        String baseUrl = openai.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String path = openai.getChatCompletionsPath();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        return baseUrl + path;
    }
}
