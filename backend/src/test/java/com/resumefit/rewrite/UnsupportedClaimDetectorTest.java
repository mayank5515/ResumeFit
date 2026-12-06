package com.resumefit.rewrite;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UnsupportedClaimDetectorTest {

    private static final List<String> VOCAB = List.of("Java", "Spring Boot", "Kafka", "Kubernetes", "PostgreSQL", "Redis");

    @Test
    void honestRephrasingHasNoClaims() {
        assertThat(UnsupportedClaimDetector.detect(
                "Built APIs in Java with Spring Boot for orders",
                "Developed Java and Spring Boot APIs powering the order system", VOCAB)).isEmpty();
    }

    @Test
    void inventedMetricsAreFlagged() {
        List<String> claims = UnsupportedClaimDetector.detect(
                "Improved the checkout service",
                "Improved the checkout service, cutting latency 40% and saving $2M across 3x more traffic", VOCAB);
        assertThat(claims).containsExactly(
                "Number \"40%\" isn't in the original bullet",
                "Number \"$2M\" isn't in the original bullet",
                "Number \"3x\" isn't in the original bullet");
    }

    @Test
    void numbersAlreadyInTheOriginalAreFine() {
        assertThat(UnsupportedClaimDetector.detect(
                "Cut latency by 40% for 3 services (2023).",
                "Reduced latency 40 percent across 3 services in 2023", VOCAB)).isEmpty();
    }

    @Test
    void newToolsAreFlaggedButExistingOnesAreNot() {
        List<String> claims = UnsupportedClaimDetector.detect(
                "Built services in Java and stored data in Postgres",
                "Built Java services on Kubernetes, streaming events through Kafka into PostgreSQL", VOCAB);
        assertThat(claims).containsExactly(
                "\"Kafka\" isn't mentioned in the original bullet",
                "\"Kubernetes\" isn't mentioned in the original bullet");
    }

    @Test
    void variantSpellingsCountAsTheSameTool() {
        assertThat(UnsupportedClaimDetector.detect("Deployed to k8s with SpringBoot",
                "Deployed Spring Boot services to Kubernetes", VOCAB)).isEmpty();
    }

    @Test
    void tokensThatMerelyContainDigitsAreNotNumbers() {
        assertThat(UnsupportedClaimDetector.detect("Stored files in the cloud", "Stored files in S3 and EC2", VOCAB))
                .isEmpty();
    }

    @Test
    void mergeKeepsModelClaimsFirstAndDropsDuplicates() {
        assertThat(UnsupportedClaimDetector.merge(
                List.of("Adds Kafka", "  "),
                List.of("adds kafka", "Number \"40%\" isn't in the original bullet")))
                .containsExactly("Adds Kafka", "Number \"40%\" isn't in the original bullet");
        assertThat(UnsupportedClaimDetector.merge(null, List.of())).isEmpty();
    }
}
