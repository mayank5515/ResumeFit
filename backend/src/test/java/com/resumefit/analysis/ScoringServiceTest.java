package com.resumefit.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringServiceTest {

    private final ScoringService scoring = new ScoringService(new ScoringProperties(0.20, 0.85));

    @ParameterizedTest(name = "cosine {0} -> {1}")
    @CsvSource({
            "0.20, 0.00",     // floor
            "0.85, 100.00",   // ceiling
            "0.525, 50.00",   // midpoint
            "0.10, 0.00",     // below floor clamps
            "0.95, 100.00",   // above ceiling clamps
            "-0.5, 0.00"
    })
    void embeddingScoreRescalesAndClamps(double cosine, String expected) {
        assertThat(scoring.embeddingScore(cosine)).isEqualByComparingTo(expected);
    }

    @Test
    void finalScoreIsFortySixtyBlend() {
        // 0.4 * 50 + 0.6 * 80 = 68
        assertThat(scoring.finalScore(new BigDecimal("50"), new BigDecimal("80"))).isEqualByComparingTo("68.00");
        assertThat(scoring.finalScore(new BigDecimal("100"), new BigDecimal("0"))).isEqualByComparingTo("40.00");
        assertThat(scoring.finalScore(new BigDecimal("0"), new BigDecimal("100"))).isEqualByComparingTo("60.00");
    }

    @Test
    void finalScoreRoundsHalfUpToTwoDecimals() {
        // 0.4 * 33.33 + 0.6 * 66.67 = 13.332 + 40.002 = 53.334
        assertThat(scoring.finalScore(new BigDecimal("33.33"), new BigDecimal("66.67"))).isEqualByComparingTo("53.33");
    }

    @Test
    void llmScoreIsClamped() {
        assertThat(ScoringService.clampScore(140)).isEqualByComparingTo("100.00");
        assertThat(ScoringService.clampScore(-3)).isEqualByComparingTo("0.00");
    }

    @Test
    void invalidRangeFailsFast() {
        assertThatThrownBy(() -> new ScoringProperties(0.8, 0.2)).isInstanceOf(IllegalStateException.class);
    }
}
