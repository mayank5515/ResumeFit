package com.resumefit.llm;

/** The AI provider can't be used right now (no key, provider down, quota). Mapped to HTTP 503. */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }

    public LlmUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
