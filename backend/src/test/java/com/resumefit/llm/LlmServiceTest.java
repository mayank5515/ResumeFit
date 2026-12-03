package com.resumefit.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.support.FakeLlmGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LlmServiceTest {

    record Sample(String name, int score, List<String> tags) {}

    private final ObjectMapper mapper = new ObjectMapper();
    private final LlmProperties props = new LlmProperties("k", "m", "e", 0.2, FakeLlmGateway.DIMENSIONS, 100);
    private FakeLlmGateway gateway;
    private LlmService service;

    @BeforeEach
    void setUp() {
        gateway = new FakeLlmGateway();
        service = new LlmService(gateway, new JsonSchemaValidator(mapper), mapper, props);
    }

    private Sample call() {
        return service.structured(LlmTask.PARSE_JD, "system", "user", Sample.class,
                s -> s.score() > 100 ? List.of("score must be at most 100") : List.of());
    }

    @Test
    void validAnswerOnFirstTry() {
        gateway.enqueue(LlmTask.PARSE_JD, "{\"name\":\"a\",\"score\":5,\"tags\":[\"x\"]}");
        assertThat(call()).isEqualTo(new Sample("a", 5, List.of("x")));
        assertThat(gateway.requests()).hasSize(1);
        assertThat(gateway.requests().get(0).jsonSchema()).contains("\"score\"").contains("\"required\"");
    }

    @Test
    void invalidJsonIsRetriedOnceWithTheProblem() {
        gateway.enqueue(LlmTask.PARSE_JD, "not json at all", "{\"name\":\"a\",\"score\":5,\"tags\":[]}");
        assertThat(call().name()).isEqualTo("a");
        assertThat(gateway.requests()).hasSize(2);
        assertThat(gateway.requests().get(1).userPrompt()).contains("previous answer was rejected").contains("not valid JSON");
    }

    @Test
    void schemaViolationIsRetried() {
        gateway.enqueue(LlmTask.PARSE_JD, "{\"name\":\"a\",\"score\":\"high\",\"tags\":[]}",
                "{\"name\":\"a\",\"score\":7,\"tags\":[]}");
        assertThat(call().score()).isEqualTo(7);
        assertThat(gateway.requests().get(1).userPrompt()).contains("Schema violation");
    }

    @Test
    void missingRequiredFieldIsASchemaViolation() {
        gateway.enqueue(LlmTask.PARSE_JD, "{\"name\":\"a\",\"tags\":[]}", "{\"name\":\"a\",\"score\":1,\"tags\":[]}");
        assertThat(call().score()).isEqualTo(1);
        assertThat(gateway.requests()).hasSize(2);
    }

    @Test
    void semanticProblemIsRetried() {
        gateway.enqueue(LlmTask.PARSE_JD, "{\"name\":\"a\",\"score\":500,\"tags\":[]}",
                "{\"name\":\"a\",\"score\":50,\"tags\":[]}");
        assertThat(call().score()).isEqualTo(50);
        assertThat(gateway.requests().get(1).userPrompt()).contains("score must be at most 100");
    }

    @Test
    void twoInvalidAnswersThrowWithoutAThirdCall() {
        gateway.enqueue(LlmTask.PARSE_JD, "nope", "{\"name\":\"a\",\"score\":999,\"tags\":[]}");
        assertThatThrownBy(this::call)
                .isInstanceOf(LlmOutputException.class)
                .satisfies(e -> assertThat(((LlmOutputException) e).problems()).contains("score must be at most 100"));
        assertThat(gateway.requests()).hasSize(2);
    }

    @Test
    void markdownFencesAreTolerated() {
        gateway.enqueue(LlmTask.PARSE_JD, "```json\n{\"name\":\"a\",\"score\":5,\"tags\":[]}\n```");
        assertThat(call().score()).isEqualTo(5);
        assertThat(gateway.requests()).hasSize(1);
    }

    @Test
    void embeddingDimensionsAreChecked() {
        assertThat(service.embed("hello world")).hasSize(FakeLlmGateway.DIMENSIONS);
        LlmService wrongDims = new LlmService(gateway, new JsonSchemaValidator(mapper), mapper,
                new LlmProperties("k", "m", "e", 0.2, 3072, 100));
        assertThatThrownBy(() -> wrongDims.embed("hello")).isInstanceOf(LlmUnavailableException.class)
                .hasMessageContaining("expected 3072");
    }

    @Test
    void truncateCapsUntrustedInput() {
        assertThat(service.truncate("x".repeat(500))).hasSize(100);
        assertThat(service.truncate("short")).isEqualTo("short");
    }

    @Test
    void missingApiKeyGivesClearUnavailableError() {
        SpringAiLlmGateway real = new SpringAiLlmGateway(null, null,
                new LlmProperties(LlmProperties.KEY_NOT_SET, null, null, null, 0, 0));
        assertThatThrownBy(() -> real.embed("x"))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessageContaining("OPENAI_API_KEY");
    }
}
