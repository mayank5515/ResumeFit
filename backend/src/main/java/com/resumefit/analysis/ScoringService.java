package com.resumefit.analysis;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Hybrid score: {@code 0.4 × embedding score + 0.6 × LLM rubric score}, all on 0–100.
 * <p>
 * Raw cosine similarity between a resume and a JD sits in a narrow band (unrelated ≈ 0.2,
 * strong match ≈ 0.8), so it is linearly rescaled from [floor, ceiling] to 0–100 and clamped.
 */
@Component
@RequiredArgsConstructor
public class ScoringService {

    public static final double EMBEDDING_WEIGHT = 0.4;
    public static final double LLM_WEIGHT = 0.6;

    private final ScoringProperties props;

    public BigDecimal embeddingScore(double cosine) {
        double scaled = (cosine - props.cosineFloor()) / (props.cosineCeiling() - props.cosineFloor()) * 100;
        return round(clamp(scaled));
    }

    public BigDecimal finalScore(BigDecimal embeddingScore, BigDecimal llmScore) {
        double score = EMBEDDING_WEIGHT * embeddingScore.doubleValue() + LLM_WEIGHT * llmScore.doubleValue();
        return round(clamp(score));
    }

    public static BigDecimal clampScore(int value) {
        return round(clamp(value));
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(100, v));
    }

    private static BigDecimal round(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }
}
