package com.resumefit.llm;

/** Every kind of LLM call the app makes. Used for logging, the fake gateway in tests and (Phase 4) cache keys. */
public enum LlmTask {
    PARSE_RESUME,
    /** Header (contact + summary) for resumes parsed before those fields existed. */
    PARSE_HEADER,
    PARSE_JD,
    GAP_ANALYSIS,
    REWRITE_BULLETS,
    PROOF_OF_SKILL
}
