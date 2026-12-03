package com.resumefit.jd;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class JdDtos {

    private JdDtos() {}

    public record CreateJdRequest(
            @NotBlank @Size(max = 200) String company,
            @NotBlank @Size(max = 200) String role,
            @NotBlank @Size(min = 50, max = 20_000, message = "must be between 50 and 20,000 characters") String rawText) {}

    public record JdSummary(Long id, String company, String role, ParsedJd.Seniority seniority,
                            int mustHaveCount, int niceToHaveCount, Instant createdAt) {}

    public record JdDetail(Long id, String company, String role, String rawText, ParsedJd parsed, Instant createdAt) {}
}
