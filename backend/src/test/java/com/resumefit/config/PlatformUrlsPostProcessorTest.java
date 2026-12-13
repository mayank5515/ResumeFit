package com.resumefit.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlatformUrlsPostProcessorTest {

    private StandardEnvironment run(Map<String, Object> vars) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", vars));
        new PlatformUrlsPostProcessor().postProcessEnvironment(env, null);
        return env;
    }

    @Test
    void renderStyleDatabaseUrlBecomesJdbcSettings() {
        StandardEnvironment env = run(Map.of("DATABASE_URL",
                "postgresql://resumefit:p%40ss%3Aword@dpg-abc123-a:5432/resumefit"));
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://dpg-abc123-a:5432/resumefit");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("resumefit");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("p@ss:word");
    }

    @Test
    void defaultPortAndQueryAreHandled() {
        assertThat(PlatformUrlsPostProcessor.jdbcProperties("postgres://u:p@db.example.com/app?sslmode=require")
                .get("spring.datasource.url")).isEqualTo("jdbc:postgresql://db.example.com:5432/app?sslmode=require");
    }

    @Test
    void explicitDbUrlWins() {
        StandardEnvironment env = run(Map.of("DATABASE_URL", "postgresql://u:p@h:5432/d", "DB_URL", "jdbc:postgresql://local:5432/x"));
        assertThat(env.getProperty("spring.datasource.url")).isNull(); // left to application.yml (DB_URL)
    }

    @Test
    void redisUrlIsPassedThrough() {
        assertThat(run(Map.of("REDIS_URL", "redis://red-xyz:6379")).getProperty("spring.data.redis.url"))
                .isEqualTo("redis://red-xyz:6379");
    }

    @Test
    void nothingSetChangesNothing() {
        StandardEnvironment env = run(Map.of());
        assertThat(env.getProperty("spring.datasource.url")).isNull();
        assertThat(env.getProperty("spring.data.redis.url")).isNull();
    }

    @Test
    void wrongSchemeFailsClearly() {
        assertThatThrownBy(() -> PlatformUrlsPostProcessor.jdbcProperties("mysql://u:p@h/d"))
                .hasMessageContaining("postgres");
    }
}
