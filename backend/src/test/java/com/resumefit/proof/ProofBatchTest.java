package com.resumefit.proof;

import com.resumefit.analysis.GapAssessment.MissingSkill;
import com.resumefit.analysis.GapAssessment.Priority;
import com.resumefit.analysis.GapAssessment.WeakSkill;
import com.resumefit.analysis.GapResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ProofBatchTest {

    private static ProofOfSkill p(String skill, int hours) {
        return new ProofOfSkill(skill, "Build a thing", hours, "Proves it");
    }

    @Test
    void oneValidItemPerSkillPasses() {
        assertThat(new ProofBatch(List.of(p("kafka", 8), p("Kubernetes", 6))).problems(List.of("Kafka", "k8s"))).isEmpty();
    }

    @Test
    void badHoursUnknownAndMissingSkillsAreReported() {
        List<String> problems = new ProofBatch(List.of(p("Kafka", 0), p("Rust", 5), p("Kafka", 200)))
                .problems(List.of("Kafka", "Redis"));
        assertThat(problems)
                .anyMatch(s -> s.contains("estimatedHours for \"Kafka\" must be between 1 and 80 (was 0)"))
                .anyMatch(s -> s.contains("\"Rust\" was not requested"))
                .anyMatch(s -> s.contains("\"Kafka\" appears more than once"))
                .anyMatch(s -> s.contains("missing items for skills [Redis]"));
    }

    @Test
    void skillsToProveOrdersMustThenNiceThenWeakAndCaps() {
        GapResult gap = new GapResult(List.of(),
                List.of(new MissingSkill("Kubernetes", Priority.NICE), new MissingSkill("Kafka", Priority.MUST)),
                List.of(new WeakSkill("Redis", "no bullet")));
        assertThat(ProofService.skillsToProve(gap)).containsExactly("Kafka", "Kubernetes", "Redis");

        GapResult many = new GapResult(List.of(),
                IntStream.range(0, 12).mapToObj(i -> new MissingSkill("s" + i, Priority.MUST)).toList(), List.of());
        assertThat(ProofService.skillsToProve(many)).hasSize(ProofService.MAX_SKILLS);
    }
}
