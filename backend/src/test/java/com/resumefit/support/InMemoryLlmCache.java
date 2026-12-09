package com.resumefit.support;

import com.resumefit.llm.LlmCache;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Map-backed cache for unit tests. */
public class InMemoryLlmCache implements LlmCache {

    public final Map<String, String> texts = new ConcurrentHashMap<>();
    public final Map<String, float[]> vectors = new ConcurrentHashMap<>();

    @Override
    public Optional<String> getText(String key) {
        return Optional.ofNullable(texts.get(key));
    }

    @Override
    public void putText(String key, String value) {
        texts.put(key, value);
    }

    @Override
    public Optional<float[]> getVector(String key) {
        return Optional.ofNullable(vectors.get(key));
    }

    @Override
    public void putVector(String key, float[] vector) {
        vectors.put(key, vector);
    }
}
