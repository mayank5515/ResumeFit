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
 *   <li>Logs task, model, attempt, latency, token usage and cache hit/miss for every call.</li>
 * </ol>
 * Validated answers and embeddings are cached ({@link LlmCache}, Redis) under a SHA-256 of
 * everything that affects them, so asking the same question twice costs nothing the second time.
 */
@Slf4j
@Service
public class LlmService {

    private static final int MAX_ATTEMPTS = 2;

    private final LlmGateway gateway;
    private final JsonSchemaValidator schemaValidator;
    private final ObjectMapper objectMapper;
    private final LlmProperties props;
    private final LlmCache cache;
    private final Map<Class<?>, String> schemas = new ConcurrentHashMap<>();

    public LlmService(LlmGateway gateway, JsonSchemaValidator schemaValidator, ObjectMapper objectMapper,
                      LlmProperties props, LlmCache cache) {
        this.gateway = gateway;
        this.schemaValidator = schemaValidator;
        this.objectMapper = objectMapper;
        this.props = props;
        this.cache = cache;
    }

    /** Cache behaviour for one call. */
    public enum CacheMode {
        /** Use a cached answer if there is one, otherwise call the model and cache the answer. */
        USE,
        /** Always call the model ("Regenerate"), then replace the cached answer. */
        REFRESH
    }

    /** Structured call with no extra semantic checks. */
    public <T> T structured(LlmTask task, String systemPrompt, String userPrompt, Class<T> type) {
        return structured(task, systemPrompt, userPrompt, type, t -> List.of());
    }

    public <T> T structured(LlmTask task, String systemPrompt, String userPrompt, Class<T> type,
                            Function<T, List<String>> semanticCheck) {
        return structured(task, systemPrompt, userPrompt, type, semanticCheck, CacheMode.USE);
    }

    /**
     * @param semanticCheck returns human-readable problems (empty = valid); they are sent back to the
     *                      model on the retry, so phrase them as instructions.
     */
    public <T> T structured(LlmTask task, String systemPrompt, String userPrompt, Class<T> type,
                            Function<T, List<String>> semanticCheck, CacheMode mode) {
        String schema = schemaFor(type);
        String key = CacheKeys.chat(props.chatModel(), task, schema, systemPrompt, userPrompt);
        if (mode == CacheMode.USE) {
            var cached = cache.getText(key);
            if (cached.isPresent()) {
                // Re-validated on the way out: an entry from an older schema simply counts as a miss.
                ParseResult<T> hit = parse(cached.get(), schema, type, semanticCheck);
                if (hit.problems().isEmpty()) {
                    log.info("llm task={} cache=hit", task);
                    return hit.value();
                }
                log.warn("llm task={} cached answer no longer valid, calling the model", task);
            }
        }
        String userMessage = userPrompt;
        List<String> problems = List.of();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long start = System.nanoTime();
            LlmCompletion completion = gateway.complete(
                    new LlmRequest(task, systemPrompt, userMessage, schema, type.getSimpleName()));
            long latencyMs = (System.nanoTime() - start) / 1_000_000;

            ParseResult<T> result = parse(completion.text(), schema, type, semanticCheck);
            problems = result.problems();
            log.info("llm task={} cache=miss model={} attempt={} latencyMs={} promptTokens={} completionTokens={} outcome={}",
                    task, completion.model(), attempt, latencyMs, completion.promptTokens(),
                    completion.completionTokens(), problems.isEmpty() ? "ok" : "invalid");
            if (problems.isEmpty()) {
                cache.putText(key, stripFences(completion.text()));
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
        String key = CacheKeys.embedding(gateway.embeddingModel(), props.embeddingDimensions(), input);
        var cached = cache.getVector(key);
        if (cached.isPresent() && cached.get().length == props.embeddingDimensions()) {
            log.info("llm task=EMBED cache=hit");
            return cached.get();
        }
        long start = System.nanoTime();
        float[] vector = gateway.embed(input);
        log.info("llm task=EMBED cache=miss model={} latencyMs={} inputChars={}", gateway.embeddingModel(),
                (System.nanoTime() - start) / 1_000_000, input.length());
        if (vector != null && vector.length == props.embeddingDimensions()) {
            cache.putVector(key, vector);
        }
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
