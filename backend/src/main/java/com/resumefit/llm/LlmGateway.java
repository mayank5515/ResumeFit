package com.resumefit.llm;

/**
 * The only place that talks to the AI provider. Everything above it (validation, retry, logging,
 * caching later) lives in {@link LlmService}, so tests swap this interface for a fake and exercise
 * the real service logic without network calls.
 */
public interface LlmGateway {

    LlmCompletion complete(LlmRequest request);

    float[] embed(String text);

    String embeddingModel();
}
