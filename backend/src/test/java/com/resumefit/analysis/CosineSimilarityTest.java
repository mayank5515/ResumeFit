package com.resumefit.analysis;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class CosineSimilarityTest {

    @Test
    void identicalVectorsAreOne() {
        assertThat(CosineSimilarity.of(new float[]{1, 2, 3}, new float[]{1, 2, 3})).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void scaleDoesNotMatter() {
        assertThat(CosineSimilarity.of(new float[]{1, 2, 3}, new float[]{2, 4, 6})).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void orthogonalIsZeroAndOppositeIsMinusOne() {
        assertThat(CosineSimilarity.of(new float[]{1, 0}, new float[]{0, 1})).isCloseTo(0.0, within(1e-9));
        assertThat(CosineSimilarity.of(new float[]{1, 0}, new float[]{-1, 0})).isCloseTo(-1.0, within(1e-9));
    }

    @Test
    void zeroVectorGivesZeroInsteadOfNaN() {
        assertThat(CosineSimilarity.of(new float[]{0, 0}, new float[]{1, 1})).isZero();
    }

    @Test
    void differentLengthsAreRejected() {
        assertThatThrownBy(() -> CosineSimilarity.of(new float[]{1}, new float[]{1, 2}))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
