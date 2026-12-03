package com.resumefit.support;

import com.resumefit.llm.LlmCompletion;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmRequest;
import com.resumefit.llm.LlmTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stand-in for OpenAI in tests. Returns canned JSON per task (or queued overrides) and
 * deterministic "bag of words" embeddings, so similar texts really get similar vectors.
 */
public class FakeLlmGateway implements LlmGateway {

    public static final int DIMENSIONS = 1536;

    public static final String RESUME_JSON = """
            {"skills":["Java","Spring Boot","PostgreSQL","Redis","Docker"],
             "experience":[{"company":"Acme Corp","role":"Software Engineer","period":"2022 - Present",
               "bullets":["Built REST APIs in Java and Spring Boot for the order system",
                          "Designed PostgreSQL schemas and ran services with Docker"]}],
             "projects":[{"name":"ShopLite","bullets":["E-commerce demo with cart and checkout"],"tech":["React","Java"]}],
             "education":[{"institution":"State University","degree":"B.Tech Computer Science","year":"2022"}]}
            """;

    public static final String JD_JSON = """
            {"role":"Backend Engineer","seniority":"MID",
             "mustHave":["Java","Spring Boot","Kafka"],
             "niceToHave":["Kubernetes","Redis","Java"],
             "responsibilities":["Build backend services","Own APIs end to end"]}
            """;

    /** Kubernetes is deliberately tagged MUST (wrong) and Redis "matched" (no evidence) to exercise reconciliation. */
    public static final String GAP_JSON = """
            {"llmScore":72,
             "rubric":{"mustHaveCoverage":67,"evidenceStrength":70,"seniorityFit":80,"responsibilitiesFit":75},
             "matched":["Java","Spring Boot","Redis"],
             "missing":[{"skill":"Kafka","priority":"MUST"},{"skill":"Kubernetes","priority":"MUST"}],
             "weak":[],
             "summary":"Solid Java and Spring Boot background; Kafka is the main gap."}
            """;

    private final Map<LlmTask, Deque<String>> queued = new EnumMap<>(LlmTask.class);
    private final List<LlmRequest> requests = Collections.synchronizedList(new ArrayList<>());

    public synchronized void enqueue(LlmTask task, String... responses) {
        queued.computeIfAbsent(task, t -> new ArrayDeque<>()).addAll(List.of(responses));
    }

    public synchronized void reset() {
        queued.clear();
        requests.clear();
    }

    public List<LlmRequest> requests() {
        return List.copyOf(requests);
    }

    @Override
    public synchronized LlmCompletion complete(LlmRequest request) {
        requests.add(request);
        Deque<String> q = queued.get(request.task());
        String text = q != null && !q.isEmpty() ? q.poll() : switch (request.task()) {
            case PARSE_RESUME -> RESUME_JSON;
            case PARSE_JD -> JD_JSON;
            case GAP_ANALYSIS -> GAP_JSON;
        };
        return new LlmCompletion(text, "fake-model", 100, 50);
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[DIMENSIONS];
        for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9+#]+")) {
            if (token.length() < 2) continue;
            v[Math.floorMod(token.hashCode(), DIMENSIONS)] += 1f;
        }
        v[0] += 0.5f; // never a zero vector
        return v;
    }

    @Override
    public String embeddingModel() {
        return "fake-embedding";
    }
}
