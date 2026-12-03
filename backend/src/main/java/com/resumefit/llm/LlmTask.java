package com.resumefit.llm;

/** Every kind of LLM call the app makes. Used for logging, the fake gateway in tests and (Phase 4) cache keys. */
public enum LlmTask {
    PARSE_RESUME,
    PARSE_JD,
    GAP_ANALYSIS
}
