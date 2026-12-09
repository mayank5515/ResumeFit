package com.resumefit.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.support.ApiTestClient;
import com.resumefit.support.FakeLlmGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real Redis: identical AI work is served from the cache, Regenerate bypasses it. */
@AutoConfigureMockMvc
class CachingIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LlmGateway gateway;
    @Autowired StringRedisTemplate redis;

    private ApiTestClient api;

    private FakeLlmGateway fake() {
        return (FakeLlmGateway) gateway;
    }

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mvc, json);
        fake().reset();
    }

    @Test
    void sameResumeAndJdAreServedFromRedisTheSecondTime() throws Exception {
        String alice = api.register();
        api.upload(alice);
        api.createJd(alice, "Stripe", ApiTestClient.jdText("Stripe"));
        assertThat(fake().requests()).hasSize(2); // parse resume + parse JD

        // Another user uploading the same file and JD: same inputs, so no new AI calls (and no new embeddings).
        String bob = api.register();
        api.upload(bob);
        api.createJd(bob, "Stripe", ApiTestClient.jdText("Stripe"));
        assertThat(fake().requests()).hasSize(2);

        assertThat(redis.keys("llm:parse_resume:*")).hasSize(1);
        assertThat(redis.keys("llm:parse_jd:*")).hasSize(1);
        assertThat(redis.keys("emb:*")).hasSize(2);
        assertThat(redis.getExpire(redis.keys("llm:parse_jd:*").iterator().next())).isPositive(); // has a TTL
    }

    @Test
    void regenerateCallsTheModelAgainButANormalRequestReusesTheAnswer() throws Exception {
        String token = api.register();
        long resumeId = api.upload(token);
        long jdId = api.createJd(token, "Stripe", ApiTestClient.jdText("Stripe"));
        String analysis = mvc.perform(post("/api/analyses").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jdId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long analysisId = json.readTree(analysis).get("id").asLong();

        mvc.perform(post("/api/analyses/" + analysisId + "/rewrites").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/analyses/" + analysisId + "/rewrites").header("Authorization", token)).andExpect(status().isOk());
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.REWRITE_BULLETS)).hasSize(1);

        fake().enqueue(LlmTask.REWRITE_BULLETS, FakeLlmGateway.REWRITE_JSON.replace(
                "Designed PostgreSQL schemas and containerised the services with Docker", "A fresh take on the schema work"));
        mvc.perform(post("/api/analyses/" + analysisId + "/rewrites?regenerate=true").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewrites[1].rewritten").value("A fresh take on the schema work"));
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.REWRITE_BULLETS)).hasSize(2);

        // The refreshed answer replaced the cached one.
        mvc.perform(post("/api/analyses/" + analysisId + "/rewrites").header("Authorization", token))
                .andExpect(jsonPath("$.rewrites[1].rewritten").value("A fresh take on the schema work"));
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.REWRITE_BULLETS)).hasSize(2);
    }
}
