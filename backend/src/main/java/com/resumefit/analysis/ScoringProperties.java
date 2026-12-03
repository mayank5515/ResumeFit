package com.resumefit.analysis;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.scoring")
public record ScoringProperties(double cosineFloor, double cosineCeiling) {

    public ScoringProperties {
        if (cosineCeiling <= cosineFloor) {
            throw new IllegalStateException("app.scoring.cosine-ceiling must be greater than cosine-floor");
        }
    }
}
