package com.resumefit.llm;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BlankApiKeyDefaulterTest {

    private String keyAfter(Map<String, Object> props) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", props));
        new BlankApiKeyDefaulter().postProcessEnvironment(env, null);
        return env.getProperty(BlankApiKeyDefaulter.KEY);
    }

    @Test
    void blankKeyBecomesNotSet() {
        assertThat(keyAfter(Map.of(BlankApiKeyDefaulter.KEY, ""))).isEqualTo(LlmProperties.KEY_NOT_SET);
        assertThat(keyAfter(Map.of(BlankApiKeyDefaulter.KEY, "   "))).isEqualTo(LlmProperties.KEY_NOT_SET);
    }

    @Test
    void missingKeyBecomesNotSet() {
        assertThat(keyAfter(Map.of())).isEqualTo(LlmProperties.KEY_NOT_SET);
    }

    @Test
    void realKeyIsKept() {
        assertThat(keyAfter(Map.of(BlankApiKeyDefaulter.KEY, "sk-test-123"))).isEqualTo("sk-test-123");
    }
}
