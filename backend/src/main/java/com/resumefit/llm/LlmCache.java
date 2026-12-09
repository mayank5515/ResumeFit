package com.resumefit.llm;

import java.util.Optional;

/** Cache for validated LLM answers and embeddings. Implementations must never throw: a broken cache is a miss. */
public interface LlmCache {

    Optional<String> getText(String key);

    void putText(String key, String value);

    Optional<float[]> getVector(String key);

    void putVector(String key, float[] vector);
}
