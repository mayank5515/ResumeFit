package com.resumefit.llm;

/** Raw answer from the model plus the numbers we log. Token counts can be null if the provider omits them. */
public record LlmCompletion(String text, String model, Integer promptTokens, Integer completionTokens) {}
