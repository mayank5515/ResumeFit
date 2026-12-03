package com.resumefit.analysis;

/** Cosine similarity of two embeddings, in [-1, 1]. Pure function. */
public final class CosineSimilarity {

    private CosineSimilarity() {}

    public static double of(float[] a, float[] b) {
        if (a == null || b == null) throw new IllegalArgumentException("Embeddings must not be null");
        if (a.length != b.length) {
            throw new IllegalArgumentException("Embedding sizes differ: " + a.length + " vs " + b.length);
        }
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if (normA == 0 || normB == 0) return 0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
