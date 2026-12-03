package com.resumefit.resume;

import java.time.Instant;

public final class ResumeDtos {

    private ResumeDtos() {}

    public record ResumeSummary(Long id, String fileName, int skillCount, int experienceCount, int projectCount,
                                Instant createdAt) {}

    public record ResumeDetail(Long id, String fileName, int textLength, ParsedResume parsed, Instant createdAt) {}
}
