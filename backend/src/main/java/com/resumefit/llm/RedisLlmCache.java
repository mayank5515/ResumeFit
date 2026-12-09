package com.resumefit.llm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.Optional;

/**
 * Redis-backed {@link LlmCache}. Any Redis problem (down, timeout) is logged and treated as a miss,
 * so the app keeps working without its cache, just slower and more expensive.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisLlmCache implements LlmCache {

    private final StringRedisTemplate redis;
    private final CacheProperties props;

    @Override
    public Optional<String> getText(String key) {
        if (!props.enabled()) return Optional.empty();
        try {
            return Optional.ofNullable(redis.opsForValue().get(key));
        } catch (RuntimeException e) {
            log.warn("llm cache read failed ({}), continuing without cache", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public void putText(String key, String value) {
        if (!props.enabled()) return;
        try {
            redis.opsForValue().set(key, value, props.ttl());
        } catch (RuntimeException e) {
            log.warn("llm cache write failed ({}), continuing without cache", e.getClass().getSimpleName());
        }
    }

    @Override
    public Optional<float[]> getVector(String key) {
        return getText(key).map(RedisLlmCache::decode);
    }

    @Override
    public void putVector(String key, float[] vector) {
        putText(key, encode(vector));
    }

    /** float[] → raw IEEE-754 bytes → base64: compact and exact (no rounding as with JSON numbers). */
    static String encode(float[] v) {
        ByteBuffer buf = ByteBuffer.allocate(v.length * Float.BYTES);
        for (float f : v) buf.putFloat(f);
        return Base64.getEncoder().encodeToString(buf.array());
    }

    static float[] decode(String s) {
        ByteBuffer buf = ByteBuffer.wrap(Base64.getDecoder().decode(s));
        float[] v = new float[buf.remaining() / Float.BYTES];
        for (int i = 0; i < v.length; i++) v[i] = buf.getFloat();
        return v;
    }
}
