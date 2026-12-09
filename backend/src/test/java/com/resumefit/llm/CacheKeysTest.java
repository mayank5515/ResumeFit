package com.resumefit.llm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CacheKeysTest {

    @Test
    void keyChangesWithEveryInput() {
        String base = CacheKeys.chat("gpt-4o-mini", LlmTask.PARSE_JD, "schema", "system", "user");
        assertThat(base).startsWith("llm:parse_jd:").hasSize("llm:parse_jd:".length() + 64);
        assertThat(CacheKeys.chat("gpt-4o-mini", LlmTask.PARSE_JD, "schema", "system", "user")).isEqualTo(base);
        assertThat(CacheKeys.chat("gpt-4o", LlmTask.PARSE_JD, "schema", "system", "user")).isNotEqualTo(base);
        assertThat(CacheKeys.chat("gpt-4o-mini", LlmTask.PARSE_JD, "schema2", "system", "user")).isNotEqualTo(base);
        assertThat(CacheKeys.chat("gpt-4o-mini", LlmTask.PARSE_JD, "schema", "system2", "user")).isNotEqualTo(base);
        assertThat(CacheKeys.chat("gpt-4o-mini", LlmTask.PARSE_JD, "schema", "system", "user2")).isNotEqualTo(base);
    }

    @Test
    void partsCannotBleedIntoEachOther() {
        assertThat(CacheKeys.sha256("ab", "c")).isNotEqualTo(CacheKeys.sha256("a", "bc"));
    }

    @Test
    void embeddingKeysDependOnModelDimensionsAndText() {
        String k = CacheKeys.embedding("m", 1536, "text");
        assertThat(k).startsWith("emb:");
        assertThat(CacheKeys.embedding("m", 3072, "text")).isNotEqualTo(k);
        assertThat(CacheKeys.embedding("m2", 1536, "text")).isNotEqualTo(k);
    }

    @Test
    void vectorsRoundTripExactly() {
        float[] v = {0.1f, -2.5e-7f, Float.MAX_VALUE, 0f};
        assertThat(RedisLlmCache.decode(RedisLlmCache.encode(v))).containsExactly(v);
    }
}
