package com.resumefit.version;

import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VersionContentTest {

    static final ParsedResume BASE = ParsedResume.from(new ResumeExtraction(
            List.of("Java"),
            List.of(new ResumeExtraction.Experience("Acme", "Dev", "2022", List.of("first", "second"))),
            List.of(new ResumeExtraction.Project("P", List.of("proj bullet"), List.of("Go"))),
            List.of(new ResumeExtraction.Education("Uni", "BSc", "2021"))));

    @Test
    void replacesOnlyTheGivenBullets() {
        ParsedResume v = VersionContent.apply(BASE, List.of(
                new VersionContent.Replacement("exp0-b1", "  second, improved  "),
                new VersionContent.Replacement("proj0-b0", "better project")));

        assertThat(v.allBullets()).extracting(ParsedResume.Bullet::text)
                .containsExactly("first", "second, improved", "better project");
        assertThat(v.allBullets()).extracting(ParsedResume.Bullet::id)
                .containsExactly("exp0-b0", "exp0-b1", "proj0-b0");
        assertThat(v.skills()).isEqualTo(BASE.skills());
        assertThat(v.education()).isEqualTo(BASE.education());
        assertThat(BASE.allBullets().get(1).text()).isEqualTo("second"); // base untouched
    }

    @Test
    void noReplacementsGivesAnIdenticalCopy() {
        assertThat(VersionContent.apply(BASE, List.of())).isEqualTo(BASE);
    }

    @Test
    void unknownOrDuplicateIdsAreRejected() {
        assertThatThrownBy(() -> VersionContent.apply(BASE, List.of(new VersionContent.Replacement("exp7-b0", "x"))))
                .hasMessage("Unknown bullet ids: [exp7-b0]");
        assertThatThrownBy(() -> VersionContent.apply(BASE, List.of(
                new VersionContent.Replacement("exp0-b0", "a"), new VersionContent.Replacement("exp0-b0", "b"))))
                .hasMessageContaining("more than once");
    }
}
