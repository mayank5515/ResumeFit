package com.resumefit.skills;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillNormalizerTest {

    @ParameterizedTest(name = "\"{0}\" -> \"{1}\"")
    @CsvSource({
            "Spring Boot, spring boot",
            "SpringBoot, spring boot",
            "spring-boot, spring boot",
            "'  SPRING   BOOT ', spring boot",
            "JS, javascript",
            "TS, typescript",
            "React.js, react",
            "ReactJS, react",
            "NodeJS, node.js",
            "Node.js, node.js",
            "Postgres, postgresql",
            "k8s, kubernetes",
            "Golang, go",
            "C++, c++",
            "C#, c#",
            ".NET, .net",
            "CI/CD, ci/cd",
            "RESTful APIs, rest apis",
            "Java., java"
    })
    void normalizes(String input, String expected) {
        assertThat(SkillNormalizer.normalize(input)).isEqualTo(expected);
    }

    @Test
    void blankAndNullBecomeEmpty() {
        assertThat(SkillNormalizer.normalize(null)).isEmpty();
        assertThat(SkillNormalizer.normalize("   ")).isEmpty();
    }

    @Test
    void normalizeAllDeduplicatesAndKeepsOrder() {
        assertThat(SkillNormalizer.normalizeAll(List.of("Java", "springboot", "JAVA", "Spring Boot", " ", "k8s")))
                .containsExactly("java", "spring boot", "kubernetes");
    }

    @Test
    void sameSkillComparesCanonicalForms() {
        assertThat(SkillNormalizer.sameSkill("Postgres", "PostgreSQL")).isTrue();
        assertThat(SkillNormalizer.sameSkill("Java", "JavaScript")).isFalse();
        assertThat(SkillNormalizer.sameSkill("", "")).isFalse();
    }

    @Test
    void mentionsFindsWholeWordsAndVariants() {
        String bullet = "Built REST APIs with SpringBoot, deployed on k8s and stored data in Postgres.";
        assertThat(SkillNormalizer.mentions(bullet, "Spring Boot")).isTrue();
        assertThat(SkillNormalizer.mentions(bullet, "Kubernetes")).isTrue();
        assertThat(SkillNormalizer.mentions(bullet, "PostgreSQL")).isTrue();
        assertThat(SkillNormalizer.mentions(bullet, "REST APIs")).isTrue();
    }

    @Test
    void mentionsDoesNotMatchInsideOtherWords() {
        assertThat(SkillNormalizer.mentions("Worked at Google on JavaScript tooling", "Go")).isFalse();
        assertThat(SkillNormalizer.mentions("Worked at Google on JavaScript tooling", "Java")).isFalse();
        assertThat(SkillNormalizer.mentions("Wrote services in Go and Java.", "Go")).isTrue();
        assertThat(SkillNormalizer.mentions("Wrote services in Go and Java.", "Java")).isTrue();
    }

    @Test
    void mentionsHandlesSymbols() {
        assertThat(SkillNormalizer.mentions("Game engine in C++ and tools in C#", "C++")).isTrue();
        assertThat(SkillNormalizer.mentions("Game engine in C++ and tools in C#", "C#")).isTrue();
        assertThat(SkillNormalizer.mentions("Migrated apps to .NET 8", ".NET")).isTrue();
    }

    @Test
    void impliedSkillsAreAddedConservatively() {
        assertThat(SkillNormalizer.withImplied(List.of("Postgres", "SpringBoot", "TS")))
                .contains("postgresql", "sql", "spring boot", "spring", "typescript", "javascript");
        assertThat(SkillNormalizer.withImplied(List.of("Java"))).containsExactly("java");
        assertThat(SkillNormalizer.withImplied(List.of("SQL"))).doesNotContain("postgresql"); // never the other way round
    }
}
