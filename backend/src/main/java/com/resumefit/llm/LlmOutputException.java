package com.resumefit.llm;

import java.util.List;

/** The model answered, but twice with output that failed validation. Mapped to HTTP 502. */
public class LlmOutputException extends RuntimeException {

    private final List<String> problems;

    public LlmOutputException(LlmTask task, List<String> problems) {
        super("AI returned invalid output for " + task + " after a retry");
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
