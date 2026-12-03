package com.resumefit.llm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * An empty OPENAI_API_KEY (docker-compose passes "" for unset variables, IDE run configs can too)
 * would make Spring AI refuse to start. Treat blank as "not set" so the app still boots and the
 * AI endpoints answer 503 with a clear message instead.
 */
public class BlankApiKeyDefaulter implements EnvironmentPostProcessor, Ordered {

    static final String KEY = "spring.ai.openai.api-key";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        String value;
        try {
            value = env.getProperty(KEY);
        } catch (IllegalArgumentException unresolvable) {
            value = null;
        }
        if (value == null || value.isBlank()) {
            env.getPropertySources().addFirst(
                    new MapPropertySource("blankOpenAiKeyDefault", Map.of(KEY, LlmProperties.KEY_NOT_SET)));
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE; // after application.yml and env vars are loaded
    }
}
