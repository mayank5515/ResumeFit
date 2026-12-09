package com.resumefit;

import com.resumefit.llm.LlmGateway;
import com.resumefit.support.FakeLlmGateway;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Boots the full app against a real Postgres with pgvector, so Flyway migrations and
 * Hibernate's schema validation are exercised exactly as in production. A single
 * container is shared by all integration tests (singleton pattern), and so is a real Redis
 * (LLM cache). The AI provider is replaced by {@link FakeLlmGateway}: no network calls,
 * deterministic answers.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(AbstractIntegrationTest.FakeLlmConfig.class)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @Autowired
    private StringRedisTemplate redis;

    /** Cached AI answers must not leak from one test into another. */
    @BeforeEach
    void flushRedis() {
        redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
    }

    @TestConfiguration
    static class FakeLlmConfig {
        @Bean
        @Primary
        LlmGateway fakeLlmGateway() {
            return new FakeLlmGateway();
        }
    }
}
