package com.resumefit.llm;

/**
 * One chat call: system rules, user content and the JSON schema the answer must match.
 * The schema travels separately so the gateway can use the provider's native structured output.
 */
public record LlmRequest(LlmTask task, String systemPrompt, String userPrompt, String jsonSchema, String schemaName) {}
