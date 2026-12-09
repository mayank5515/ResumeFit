package com.resumefit.market;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class MarketDtos {

    private MarketDtos() {}

    public static final int MIN_JDS = 3;
    public static final int MAX_JDS = 10;
    public static final int TOP_N = 10;

    public record CreateMarketReportRequest(
            @NotNull Long resumeId,
            @NotNull @Size(min = MIN_JDS, max = MAX_JDS, message = "pick between 3 and 10 job descriptions")
            List<@NotNull Long> jdIds) {}

    public record JdRef(Long id, String company, String role) {}

    public record ResumeRef(Long id, String fileName) {}

    /** "You cover 6 of the 10 most-asked skills; top gaps: kafka, kubernetes." */
    public record Summary(int topSkillsCovered, int topSkillsTotal, List<String> topMissing) {}

    public record MarketReportDetail(
            Long id, ResumeRef resume, List<JdRef> jds, int totalJds, List<SkillFrequency> skills, Summary summary,
            Instant createdAt) {}

    public record MarketReportSummary(
            Long id, Long resumeId, String resumeFileName, int jdCount, List<String> topSkills,
            int topSkillsCovered, int topSkillsTotal, Instant createdAt) {}
}
