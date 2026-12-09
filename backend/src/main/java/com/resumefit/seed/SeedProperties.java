package com.resumefit.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.seed")
public record SeedProperties(boolean enabled, String email, String password) {

    public SeedProperties {
        if (email == null || email.isBlank()) email = "demo@resumefit.dev";
    }
}
