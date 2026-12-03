package com.resumefit.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        String apiKey,
        String chatModel,
        String embeddingModel,
        Double temperature,
        int embeddingDimensions,
        int maxInputChars) {

    /** Placeholder used when OPENAI_API_KEY isn't set, so the app still starts (auth etc. keep working). */
    public static final String KEY_NOT_SET = "not-set";

    public LlmProperties {
        if (chatModel == null || chatModel.isBlank()) chatModel = "gpt-4o-mini";
        if (embeddingModel == null || embeddingModel.isBlank()) embeddingModel = "text-embedding-3-small";
        if (embeddingDimensions <= 0) embeddingDimensions = 1536;
        if (maxInputChars <= 0) maxInputChars = 30_000;
    }

    public boolean apiKeyConfigured() {
        return apiKey != null && !apiKey.isBlank() && !KEY_NOT_SET.equals(apiKey);
    }
}
