package com.resumefit.resume;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ParsedResumeTest {

    @Test
    void assignsStableBulletIdsAndCleansInput() {
        ParsedResume p = ParsedResume.from(new ResumeExtraction(
                Arrays.asList("Java", " Java ", "", null, "SQL"),
                List.of(new ResumeExtraction.Experience("A", "Dev", "", List.of("first", "  ", "second")),
                        new ResumeExtraction.Experience(null, "Intern", null, List.of("third"))),
                List.of(new ResumeExtraction.Project("P", List.of("p-bullet"), Arrays.asList("Go", null))),
                null));

        assertThat(p.skills()).containsExactly("Java", "SQL");
        assertThat(p.experience().get(0).bullets())
                .containsExactly(new ParsedResume.Bullet("exp0-b0", "first"), new ParsedResume.Bullet("exp0-b1", "second"));
        assertThat(p.experience().get(1).company()).isEmpty();
        assertThat(p.experience().get(1).bullets().get(0).id()).isEqualTo("exp1-b0");
        assertThat(p.projects().get(0).bullets().get(0).id()).isEqualTo("proj0-b0");
        assertThat(p.projects().get(0).tech()).containsExactly("Go");
        assertThat(p.education()).isEmpty();
        assertThat(p.allBullets()).extracting(ParsedResume.Bullet::id)
                .containsExactly("exp0-b0", "exp0-b1", "exp1-b0", "proj0-b0");
    }

    @Test
    void emptyWhenNothingUseful() {
        assertThat(ParsedResume.from(new ResumeExtraction(List.of(), List.of(), List.of(), List.of())).isEmpty()).isTrue();
    }

    @Test
    void safeFileNameStripsPathsAndCapsLength() {
        assertThat(ResumeService.safeFileName("C:\\Users\\me\\cv.pdf")).isEqualTo("cv.pdf");
        assertThat(ResumeService.safeFileName("../../etc/cv.pdf")).isEqualTo("cv.pdf");
        assertThat(ResumeService.safeFileName(null)).isEqualTo("resume");
        assertThat(ResumeService.safeFileName("a".repeat(300) + ".pdf")).hasSize(255).endsWith(".pdf");
    }
}
