package com.resumefit.market;

import com.resumefit.jd.ParsedJd;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarketAggregatorTest {

    private static ParsedJd jd(List<String> must, List<String> nice) {
        return new ParsedJd("Backend", ParsedJd.Seniority.MID, must, nice, List.of());
    }

    private final ParsedResume resume = ParsedResume.from(new ResumeExtraction(
            List.of("Java", "SpringBoot", "Postgres"),
            List.of(new ResumeExtraction.Experience("Acme", "Dev", "", List.of("Deployed services with Docker"))),
            List.of(new ResumeExtraction.Project("P", List.of("x"), List.of("React"))),
            List.of()));

    @Test
    void normalizesCountsAndChecksCoverage() {
        List<SkillFrequency> skills = MarketAggregator.aggregate(List.of(
                jd(List.of("Java", "Spring Boot", "Kafka"), List.of("Kubernetes")),
                jd(List.of("java", "springboot"), List.of("k8s", "Docker")),
                jd(List.of("JAVA", "Kafka"), List.of("spring-boot", "React.js"))), resume);

        assertThat(skills).extracting(SkillFrequency::skill)
                .containsExactly("java", "spring boot", "kafka", "kubernetes", "docker", "react");

        SkillFrequency java = skills.get(0);
        assertThat(java.count()).isEqualTo(3);
        assertThat(java.frequency()).isEqualTo(100.0);
        assertThat(java.mustHaveCount()).isEqualTo(3);
        assertThat(java.covered()).isTrue();

        SkillFrequency springBoot = skills.get(1);
        assertThat(springBoot.count()).isEqualTo(3);
        assertThat(springBoot.mustHaveCount()).isEqualTo(2); // nice-to-have in the third JD
        assertThat(springBoot.covered()).isTrue();           // "SpringBoot" in the resume

        SkillFrequency kafka = skills.get(2);
        assertThat(kafka.frequency()).isEqualTo(66.7);
        assertThat(kafka.covered()).isFalse();

        assertThat(skills.get(3).count()).isEqualTo(2);        // Kubernetes + k8s
        assertThat(skills.get(4).covered()).isTrue();          // Docker only in a bullet = evidence
        assertThat(skills.get(5).covered()).isTrue();          // React from project tech
    }

    @Test
    void aSkillListedTwiceInOneJdCountsOnceAndMustWins() {
        List<SkillFrequency> skills = MarketAggregator.aggregate(List.of(
                jd(List.of("Kafka"), List.of("kafka", "Apache Kafka")),
                jd(List.of(), List.of("Kafka")),
                jd(List.of(), List.of())), resume);
        assertThat(skills).hasSize(1);
        assertThat(skills.get(0).count()).isEqualTo(2);
        assertThat(skills.get(0).mustHaveCount()).isEqualTo(1);
        assertThat(skills.get(0).frequency()).isEqualTo(66.7);
    }

    @Test
    void summaryCountsTopTenAndListsTopGaps() {
        List<SkillFrequency> skills = List.of(
                new SkillFrequency("java", 3, 100, 3, true),
                new SkillFrequency("kafka", 3, 100, 2, false),
                new SkillFrequency("docker", 2, 66.7, 0, true),
                new SkillFrequency("aws", 1, 33.3, 0, false));
        MarketDtos.Summary s = MarketService.summarize(skills);
        assertThat(s.topSkillsCovered()).isEqualTo(2);
        assertThat(s.topSkillsTotal()).isEqualTo(4);
        assertThat(s.topMissing()).containsExactly("kafka", "aws");
    }

    @Test
    void specificDatabaseCoversAGenericSqlRequirement() {
        List<SkillFrequency> skills = MarketAggregator.aggregate(List.of(
                jd(List.of("SQL", "Spring"), List.of()), jd(List.of("MongoDB"), List.of()), jd(List.of(), List.of())), resume);
        assertThat(skills).filteredOn(s -> s.skill().equals("sql")).singleElement()
                .satisfies(s -> assertThat(s.covered()).isTrue());       // resume has Postgres
        assertThat(skills).filteredOn(s -> s.skill().equals("spring")).singleElement()
                .satisfies(s -> assertThat(s.covered()).isTrue());       // resume has SpringBoot
        assertThat(skills).filteredOn(s -> s.skill().equals("mongodb")).singleElement()
                .satisfies(s -> assertThat(s.covered()).isFalse());
    }

    @Test
    void percentRounding() {
        assertThat(MarketAggregator.percent(1, 3)).isEqualTo(33.3);
        assertThat(MarketAggregator.percent(2, 3)).isEqualTo(66.7);
        assertThat(MarketAggregator.percent(0, 0)).isZero();
    }
}
