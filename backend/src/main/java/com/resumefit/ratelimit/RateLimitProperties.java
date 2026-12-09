package com.resumefit.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(int aiRequestsPerHour) {

    public RateLimitProperties {
        if (aiRequestsPerHour <= 0) aiRequestsPerHour = 20;
    }
}
