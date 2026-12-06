package com.resumefit.resume;

/** What the LLM returns for {@code PARSE_HEADER}. */
public record ResumeHeader(Contact contact, String summary) {}
