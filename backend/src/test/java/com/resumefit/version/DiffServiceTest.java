package com.resumefit.version;

import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import com.resumefit.version.DiffService.ChangeType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DiffServiceTest {

    private final ParsedResume base = VersionContentTest.BASE;

    @Test
    void identicalContentHasNoChanges() {
        DiffService.Result r = DiffService.diff(base, base);
        assertThat(r.stats()).isEqualTo(new DiffService.Stats(0, 0, 0, 3));
        assertThat(r.leftText()).isEqualTo(r.rightText());
    }

    @Test
    void changedBulletsAreMatchedById() {
        ParsedResume v = VersionContent.apply(base, List.of(new VersionContent.Replacement("exp0-b1", "second, better")));
        DiffService.Result r = DiffService.diff(base, v);

        assertThat(r.stats()).isEqualTo(new DiffService.Stats(1, 0, 0, 2));
        DiffService.BulletChange c = r.changes().stream().filter(x -> x.type() == ChangeType.CHANGED).findFirst().orElseThrow();
        assertThat(c.bulletId()).isEqualTo("exp0-b1");
        assertThat(c.section()).isEqualTo("Dev · Acme");
        assertThat(c.before()).isEqualTo("second");
        assertThat(c.after()).isEqualTo("second, better");
        assertThat(r.leftText()).contains("• second\n");
        assertThat(r.rightText()).contains("• second, better\n");
    }

    @Test
    void addedAndRemovedBulletsAreReported() {
        ParsedResume other = ParsedResume.from(new ResumeExtraction(List.of("Java"),
                List.of(new ResumeExtraction.Experience("Acme", "Dev", "2022", List.of("first"))),
                List.of(new ResumeExtraction.Project("P", List.of("proj bullet", "new one"), List.of("Go"))),
                List.of()));
        DiffService.Result r = DiffService.diff(base, other);

        assertThat(r.stats()).isEqualTo(new DiffService.Stats(0, 1, 1, 2));
        assertThat(r.changes()).filteredOn(c -> c.type() == ChangeType.REMOVED)
                .extracting(DiffService.BulletChange::bulletId).containsExactly("exp0-b1");
        assertThat(r.changes()).filteredOn(c -> c.type() == ChangeType.ADDED)
                .extracting(DiffService.BulletChange::bulletId).containsExactly("proj0-b1");
    }

    @Test
    void renderIsReadableAndCoversAllSections() {
        String text = DiffService.render(base);
        assertThat(text).isEqualTo("""
                SKILLS
                Java

                EXPERIENCE
                Dev · Acme (2022)
                • first
                • second

                PROJECTS
                P (Go)
                • proj bullet

                EDUCATION
                BSc · Uni · 2021
                """);
    }
}
