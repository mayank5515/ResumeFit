package com.resumefit.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(boolean enabled, Duration ttl) {

    public CacheProperties {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) ttl = Duration.ofDays(7);
    }
}
