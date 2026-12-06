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
             "education":[{"institution":"State University","degree":"B.Tech Computer Science","year":"2022"}],
             "contact":{"name":"Jane Developer","email":"jane@example.com","phone":"+1 555 0100","location":"Pune, India",
                        "links":["github.com/jane-dev"]},
             "summary":"Backend engineer who likes clean APIs."}
            """;

    /** Header for resumes stored before contact/summary existed. */
    public static final String HEADER_JSON = """
            {"contact":{"name":"Jane Developer","email":"jane@example.com","phone":"","location":"","links":[]},
             "summary":""}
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

    /**
     * The first rewrite invents "40%" and "Kafka" while the model reports no unsupported claims, so
     * tests can prove that Java's own check catches them.
     */
    public static final String REWRITE_JSON = """
            {"rewrites":[
              {"sourceBulletId":"exp0-b0",
               "rewritten":"Built Spring Boot REST APIs in Java for the order system, cutting latency by 40% with Kafka",
               "keywordsAdded":["REST APIs","Kafka"],"unsupportedClaims":[]},
              {"sourceBulletId":"exp0-b1",
               "rewritten":"Designed PostgreSQL schemas and containerised the services with Docker",
               "keywordsAdded":[],"unsupportedClaims":[]},
              {"sourceBulletId":"proj0-b0",
               "rewritten":"Built an e-commerce demo with cart and checkout flows",
               "keywordsAdded":[],"unsupportedClaims":["describes checkout flows in more detail than the original"]}
            ]}
            """;

    public static final String PROOF_JSON = """
            {"items":[
              {"skill":"Kafka","miniProject":"Event-driven order pipeline with a Kafka producer, consumer and dead-letter topic.",
               "estimatedHours":8,"whatItProves":"Async messaging and idempotent consumers."},
              {"skill":"Kubernetes","miniProject":"Deploy the ShopLite API to a local kind cluster with a Helm chart.",
               "estimatedHours":6,"whatItProves":"Container orchestration basics: deployments, services, config."},
              {"skill":"Redis","miniProject":"Add a cache-aside layer with TTLs and hit-rate metrics to a REST API.",
               "estimatedHours":4,"whatItProves":"Caching strategy and invalidation."}
            ]}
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
            case PARSE_HEADER -> HEADER_JSON;
            case PARSE_JD -> JD_JSON;
            case GAP_ANALYSIS -> GAP_JSON;
            case REWRITE_BULLETS -> REWRITE_JSON;
            case PROOF_OF_SKILL -> PROOF_JSON;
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
