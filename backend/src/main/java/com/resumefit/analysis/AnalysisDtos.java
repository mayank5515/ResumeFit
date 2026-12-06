package com.resumefit.analysis;

import com.resumefit.analysis.GapAssessment.MissingSkill;
import com.resumefit.analysis.GapAssessment.Rubric;
import com.resumefit.analysis.GapAssessment.WeakSkill;
import com.resumefit.jd.JdDtos.CreateJdRequest;
import com.resumefit.jd.ParsedJd;
import com.resumefit.proof.ProofOfSkill;
import com.resumefit.rewrite.BulletRewrite;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AnalysisDtos {

    private AnalysisDtos() {}

    /** Either reuse a saved JD ({@code jdId}) or paste a new one ({@code jd}), not both. */
    public record CreateAnalysisRequest(@NotNull Long resumeId, Long jdId, @Valid CreateJdRequest jd) {

        @AssertTrue(message = "provide either jdId or jd, not both")
        public boolean isJdProvided() {
            return (jdId == null) != (jd == null);
        }
    }

    public record AnalysisSummary(Long id, Long resumeId, String resumeFileName, Long jdId, String company,
                                  String role, BigDecimal score, Instant createdAt) {}

    public record ResumeRef(Long id, String fileName) {}

    public record JdRef(Long id, String company, String role, ParsedJd.Seniority seniority) {}

    /**
     * Stored in analyses.suggestions_json. Rewrites and proof-of-skill are null until generated,
     * so reopening an analysis shows them without paying for another AI call.
     */
    public record Insights(String summary, Rubric rubric, List<BulletRewrite> rewrites, List<ProofOfSkill> proofOfSkill) {

        public Insights withRewrites(List<BulletRewrite> r) {
            return new Insights(summary, rubric, r, proofOfSkill);
        }

        public Insights withProofOfSkill(List<ProofOfSkill> p) {
            return new Insights(summary, rubric, rewrites, p);
        }
    }

    public record AnalysisDetail(
            Long id,
            ResumeRef resume,
            JdRef jd,
            BigDecimal score,
            BigDecimal embeddingScore,
            BigDecimal llmScore,
            Rubric rubric,
            List<String> matched,
            List<MissingSkill> missing,
            List<WeakSkill> weak,
            String summary,
            List<BulletRewrite> rewrites,
            List<ProofOfSkill> proofOfSkill,
            Instant createdAt) {}
}
