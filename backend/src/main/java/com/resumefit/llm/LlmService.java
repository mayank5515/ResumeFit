package com.resumefit.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Single entry point for every LLM call.
 *
 * <ol>
 *   <li>Builds a JSON schema from the target record and asks the model for exactly that shape.</li>
 *   <li>Validates the answer: JSON parse → JSON schema → caller's semantic checks.</li>
 *   <li>If anything fails, retries <b>once</b>, telling the model what was wrong.</li>
 *   <li>Logs task, model, attempt, latency and token usage for every call.</li>
 * </ol>
 * Redis caching keyed by SHA-256 of the inputs is added in Phase 4, inside this class.
 */
@Slf4j
@Service
public class LlmService {

    private static final int MAX_ATTEMPTS = 2;

    private final LlmGateway gateway;
    private final JsonSchemaValidator schemaValidator;
    private final ObjectMapper objectMapper;
    private final LlmProperties props;
    private final Map<Class<?>, String> schemas = new ConcurrentHashMap<>();

    public LlmService(LlmGateway gateway, JsonSchemaValidator schemaValidator, ObjectMapper objectMapper,
                      LlmProperties props) {
        this.gateway = gateway;
        this.schemaValidator = schemaValidator;
        this.objectMapper = objectMapper;
        this.props = props;
    }

    /** Structured call with no extra semantic checks. */
    public <T> T structured(LlmTask task, String systemPrompt, String userPrompt, Class<T> type) {
        return structured(task, systemPrompt, userPrompt, type, t -> List.of());
    }

    /**
     * @param semanticCheck returns human-readable problems (empty = valid); they are sent back to the
     *                      model on the retry, so phrase them as instructions.
     */
    public <T> T structured(LlmTask task, String systemPrompt, String userPrompt, Class<T> type,
                            Function<T, List<String>> semanticCheck) {
        String schema = schemaFor(type);
        String userMessage = userPrompt;
        List<String> problems = List.of();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long start = System.nanoTime();
            LlmCompletion completion = gateway.complete(
                    new LlmRequest(task, systemPrompt, userMessage, schema, type.getSimpleName()));
            long latencyMs = (System.nanoTime() - start) / 1_000_000;

            ParseResult<T> result = parse(completion.text(), schema, type, semanticCheck);
            problems = result.problems();
            log.info("llm task={} model={} attempt={} latencyMs={} promptTokens={} completionTokens={} outcome={}",
                    task, completion.model(), attempt, latencyMs, completion.promptTokens(),
                    completion.completionTokens(), problems.isEmpty() ? "ok" : "invalid");
            if (problems.isEmpty()) {
                return result.value();
            }
            log.warn("llm task={} attempt={} invalid output: {}", task, attempt, problems);
            userMessage = userPrompt + "\n\n---\nYour previous answer was rejected for these reasons:\n- "
                    + String.join("\n- ", problems)
                    + "\nReturn a corrected JSON object that fixes every problem above.";
        }
        throw new LlmOutputException(task, problems);
    }

    /** Embedding of a text, truncated to the configured input limit. Always returns the configured dimensions. */
    public float[] embed(String text) {
        String input = truncate(text);
        long start = System.nanoTime();
        float[] vector = gateway.embed(input);
        log.info("llm task=EMBED model={} latencyMs={} inputChars={}", gateway.embeddingModel(),
                (System.nanoTime() - start) / 1_000_000, input.length());
        if (vector == null || vector.length != props.embeddingDimensions()) {
            throw new LlmUnavailableException("Embedding has " + (vector == null ? 0 : vector.length)
                    + " dimensions, expected " + props.embeddingDimensions()
                    + " (check OPENAI_EMBEDDING_MODEL)");
        }
        return vector;
    }

    /** Untrusted text (resumes, JDs) is truncated before it goes into a prompt. */
    public String truncate(String text) {
        return text.length() <= props.maxInputChars() ? text : text.substring(0, props.maxInputChars());
    }

    private <T> ParseResult<T> parse(String text, String schema, Class<T> type, Function<T, List<String>> semanticCheck) {
        if (text == null || text.isBlank()) {
            return ParseResult.invalid(List.of("The answer was empty. Return a JSON object."));
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(stripFences(text));
        } catch (JsonProcessingException e) {
            return ParseResult.invalid(List.of("The answer was not valid JSON: " + e.getOriginalMessage()));
        }
        List<String> schemaErrors = schemaValidator.validate(schema, node);
        if (!schemaErrors.isEmpty()) {
            return ParseResult.invalid(schemaErrors.stream().map(e -> "Schema violation: " + e).toList());
        }
        T value;
        try {
            value = objectMapper.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            return ParseResult.invalid(List.of("The JSON could not be mapped: " + e.getOriginalMessage()));
        }
        List<String> semantic = new ArrayList<>(semanticCheck.apply(value));
        return semantic.isEmpty() ? new ParseResult<>(value, List.of()) : ParseResult.invalid(semantic);
    }

    private String schemaFor(Class<?> type) {
        return schemas.computeIfAbsent(type, t -> new BeanOutputConverter<>(t, objectMapper).getJsonSchema());
    }

    /** Some models wrap JSON in ```json fences even when asked not to. */
    private static String stripFences(String text) {
        String t = text.strip();
        if (t.startsWith("```")) {
            int firstNewline = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return t.substring(firstNewline + 1, lastFence).strip();
            }
        }
        return t;
    }

    private record ParseResult<T>(T value, List<String> problems) {
        static <T> ParseResult<T> invalid(List<String> problems) {
            return new ParseResult<>(null, problems);
        }
    }
}
