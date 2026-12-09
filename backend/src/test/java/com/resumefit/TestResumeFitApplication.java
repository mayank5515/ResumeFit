package com.resumefit;

import com.resumefit.llm.LlmGateway;
import com.resumefit.support.FakeLlmGateway;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Runs the real app for local UI work <b>without an OpenAI key</b>: a throwaway pgvector Postgres
 * and Redis (Testcontainers) and {@link FakeLlmGateway} instead of OpenAI. Every analysis returns the same
 * canned result, so use it to click through the UI, not to judge AI quality.
 *
 * <pre>mvn spring-boot:test-run</pre>
 * Lives in test sources, so it can never end up in the production jar.
 */
public class TestResumeFitApplication {

    public static void main(String[] args) {
        SpringApplication.from(ResumeFitApplication::main)
                .with(DevConfig.class)
                .run(withDefaults(args));
    }

    private static String[] withDefaults(String[] args) {
        String[] defaults = {
                "--spring.profiles.active=test",          // test JWT secret + dummy AI key
                "--server.port=${PORT:8080}",
        };
        String[] all = new String[defaults.length + args.length];
        System.arraycopy(defaults, 0, all, 0, defaults.length);
        System.arraycopy(args, 0, all, defaults.length, args.length);
        return all;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DevConfig {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>(
                    DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));
        }

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redis() {
            return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
        }

        @Bean
        @Primary
        LlmGateway fakeLlmGateway() {
            return new FakeLlmGateway();
        }
    }
}
