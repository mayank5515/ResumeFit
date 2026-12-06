package com.resumefit.version;

import com.resumefit.resume.ParsedResume;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class VersionDtos {

    private VersionDtos() {}

    public record AcceptedRewrite(
            @NotBlank String sourceBulletId,
            @NotBlank @Size(max = 1000) String rewritten) {}

    /**
     * {@code parentVersionId} = build on an earlier version instead of the original resume.
     * {@code jdId} links the version to the job it was tailored for (optional).
     */
    public record CreateVersionRequest(
            @NotNull Long resumeId,
            Long jdId,
            @NotBlank @Size(max = 100) String label,
            Long parentVersionId,
            @NotNull @Size(max = 200) List<@Valid AcceptedRewrite> acceptedRewrites) {}

    public record VersionSummary(
            Long id, String label, Long resumeId, String resumeFileName, Long jdId, String company, String role,
            Long parentVersionId, String parentLabel, int changedBullets, Instant createdAt) {}

    public record VersionDetail(
            Long id, String label, Long resumeId, String resumeFileName, Long jdId, String company, String role,
            Long parentVersionId, ParsedResume content, Instant createdAt) {}

    /** One side of a diff: the original resume or a saved version. */
    public record Side(String kind, Long id, String label) {}

    public record DiffResponse(
            Side from, Side to, String leftText, String rightText,
            List<DiffService.BulletChange> changes, DiffService.Stats stats) {}
}
