package com.resumefit.analysis;

import com.resumefit.analysis.GapAssessment.MissingSkill;
import com.resumefit.analysis.GapAssessment.Priority;
import com.resumefit.analysis.GapAssessment.Rubric;
import com.resumefit.analysis.GapAssessment.WeakSkill;
import com.resumefit.jd.ParsedJd;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GapReconcilerTest {

    private final ParsedResume resume = ParsedResume.from(new ResumeExtraction(
            List.of("Java", "Spring Boot", "Redis", "Docker"),
            List.of(new ResumeExtraction.Experience("Acme", "Backend Engineer", "2022-2024",
                    List.of("Built SpringBoot services in Java", "Containerised everything"))),
            List.of(new ResumeExtraction.Project("Infra", List.of("CI pipeline"), List.of("Docker"))),
            List.of()));

    private final ParsedJd jd = new ParsedJd("Backend Engineer", ParsedJd.Seniority.MID,
            List.of("Java", "Spring Boot", "Kafka"), List.of("Kubernetes", "Redis", "Docker"), List.of());

    private GapAssessment assessment(List<String> matched, List<MissingSkill> missing, List<WeakSkill> weak) {
        return new GapAssessment(70, new Rubric(70, 70, 70, 70), matched, missing, weak, "summary");
    }

    @Test
    void skillListedButWithoutEvidenceMovesFromMatchedToWeak() {
        GapResult r = GapReconciler.reconcile(assessment(List.of("Java", "Spring Boot", "Redis"), List.of(), List.of()),
                resume, jd);
        assertThat(r.matched()).containsExactly("Java", "Spring Boot");
        assertThat(r.weak()).extracting(WeakSkill::skill).containsExactly("Redis");
        assertThat(r.weak().get(0).reason()).isEqualTo(GapReconciler.NO_EVIDENCE_REASON);
    }

    @Test
    void projectTechCountsAsEvidence() {
        GapResult r = GapReconciler.reconcile(assessment(List.of("Docker"), List.of(), List.of()), resume, jd);
        assertThat(r.matched()).containsExactly("Docker");
        assertThat(r.weak()).isEmpty();
    }

    @Test
    void matchedSkillNotInSkillsListIsTrustedFromModel() {
        // "REST APIs" isn't in the skills list; the model saw evidence elsewhere, so it stays matched.
        GapResult r = GapReconciler.reconcile(assessment(List.of("REST APIs"), List.of(), List.of()), resume, jd);
        assertThat(r.matched()).containsExactly("REST APIs");
    }

    @Test
    void missingPriorityIsCorrectedFromJdAndMustComesFirst() {
        GapResult r = GapReconciler.reconcile(assessment(List.of(),
                List.of(new MissingSkill("Kubernetes", Priority.MUST), new MissingSkill("kafka", Priority.NICE)),
                List.of()), resume, jd);
        assertThat(r.missing()).containsExactly(
                new MissingSkill("kafka", Priority.MUST),
                new MissingSkill("Kubernetes", Priority.NICE));
    }

    @Test
    void eachSkillLandsInExactlyOneListWithWeakThenMissingWinning() {
        GapResult r = GapReconciler.reconcile(assessment(
                List.of("Java", "Kafka", "redis", "JAVA"),
                List.of(new MissingSkill("Kafka", Priority.MUST), new MissingSkill("Redis", Priority.NICE)),
                List.of(new WeakSkill("Redis", "No bullet mentions it"))), resume, jd);
        assertThat(r.matched()).containsExactly("Java");
        assertThat(r.missing()).extracting(MissingSkill::skill).containsExactly("Kafka");
        assertThat(r.weak()).extracting(WeakSkill::skill).containsExactly("Redis");
        assertThat(r.weak().get(0).reason()).isEqualTo("No bullet mentions it");
    }

    @Test
    void nullListsFromModelAreTolerated() {
        GapResult r = GapReconciler.reconcile(new GapAssessment(50, null, null, null, null, null), resume, jd);
        assertThat(r.matched()).isEmpty();
        assertThat(r.missing()).isEmpty();
        assertThat(r.weak()).isEmpty();
    }
}
