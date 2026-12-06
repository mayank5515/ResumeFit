package com.resumefit.version;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmTask;
import com.resumefit.support.FakeLlmGateway;
import com.resumefit.support.TestDocuments;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class RewritesVersionsFlowIT extends AbstractIntegrationTest {

    static final String JD_TEXT = """
            Backend Engineer at Stripe. You have 3+ years of Java and Spring Boot and experience with Kafka.
            Nice to have: Kubernetes, Redis. You will build backend services and own APIs end to end.""";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LlmGateway gateway;

    private FakeLlmGateway fake() {
        return (FakeLlmGateway) gateway;
    }

    @BeforeEach
    void resetFake() {
        fake().reset();
    }

    /** A user with one resume, one JD and one analysis. */
    private record Setup(String token, long resumeId, long jdId, long analysisId) {}

    private Setup setup() throws Exception {
        String reg = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s@example.com\",\"password\":\"password123\",\"displayName\":\"T\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token = "Bearer " + json.readTree(reg).get("token").asText();

        String resume = mvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "jane.pdf", "application/pdf",
                                TestDocuments.pdf(TestDocuments.RESUME_LINES)))
                        .header("Authorization", token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long resumeId = json.readTree(resume).get("id").asLong();

        String analysis = mvc.perform(post("/api/analyses").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resumeId", resumeId,
                                "jd", Map.of("company", "Stripe", "role", "Backend Engineer", "rawText", JD_TEXT)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode a = json.readTree(analysis);
        return new Setup(token, resumeId, a.get("jd").get("id").asLong(), a.get("id").asLong());
    }

    @Test
    void rewritesUseStoredOriginalsAndJavaFlagsInventedClaims() throws Exception {
        Setup s = setup();
        mvc.perform(post("/api/analyses/" + s.analysisId() + "/rewrites").header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewrites.length()").value(3))
                .andExpect(jsonPath("$.rewrites[0].sourceBulletId").value("exp0-b0"))
                .andExpect(jsonPath("$.rewrites[0].original")
                        .value("Built REST APIs in Java and Spring Boot for the order system"))
                // The model reported nothing; Java caught the invented metric and tool.
                .andExpect(jsonPath("$.rewrites[0].unsupportedClaims[0]").value("Number \"40%\" isn't in the original bullet"))
                .andExpect(jsonPath("$.rewrites[0].unsupportedClaims[1]").value("\"Kafka\" isn't mentioned in the original bullet"))
                .andExpect(jsonPath("$.rewrites[1].unsupportedClaims.length()").value(0))
                // Model-reported claims are kept.
                .andExpect(jsonPath("$.rewrites[2].unsupportedClaims[0]")
                        .value("describes checkout flows in more detail than the original"));

        // The model only ever saw bullet ids and text, never the instruction to trust itself.
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.REWRITE_BULLETS).findFirst().orElseThrow()
                .userPrompt()).contains("\"exp0-b0\"").contains("\"mustHave\"");

        // Stored: reopening the analysis shows them without another AI call.
        int callsBefore = fake().requests().size();
        mvc.perform(get("/api/analyses/" + s.analysisId()).header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewrites.length()").value(3))
                .andExpect(jsonPath("$.summary").isNotEmpty());
        assertThat(fake().requests()).hasSize(callsBefore);
    }

    @Test
    void rewritesForSelectedBulletsOnly() throws Exception {
        Setup s = setup();
        fake().enqueue(LlmTask.REWRITE_BULLETS, """
                {"rewrites":[{"sourceBulletId":"exp0-b1","rewritten":"Designed PostgreSQL schemas",
                  "keywordsAdded":[],"unsupportedClaims":[]}]}""");
        mvc.perform(post("/api/analyses/" + s.analysisId() + "/rewrites").header("Authorization", s.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bulletIds\":[\"exp0-b1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewrites.length()").value(1))
                .andExpect(jsonPath("$.rewrites[0].sourceBulletId").value("exp0-b1"));

        mvc.perform(post("/api/analyses/" + s.analysisId() + "/rewrites").header("Authorization", s.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bulletIds\":[\"exp9-b9\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown bullet ids: [exp9-b9]"));
    }

    @Test
    void modelReturningUnknownBulletIdIsRetried() throws Exception {
        Setup s = setup();
        fake().enqueue(LlmTask.REWRITE_BULLETS,
                FakeLlmGateway.REWRITE_JSON.replace("\"exp0-b1\"", "\"made-up-id\""));
        mvc.perform(post("/api/analyses/" + s.analysisId() + "/rewrites").header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewrites[1].sourceBulletId").value("exp0-b1"));
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.REWRITE_BULLETS)).hasSize(2);
    }

    @Test
    void proofOfSkillCoversMissingAndWeakSkillsAndIsStored() throws Exception {
        Setup s = setup();
        mvc.perform(post("/api/analyses/" + s.analysisId() + "/proof").header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].skill").value("Kafka"))
                .andExpect(jsonPath("$.items[0].estimatedHours").value(8))
                .andExpect(jsonPath("$.items[2].skill").value("Redis"));
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.PROOF_OF_SKILL).findFirst().orElseThrow()
                .userPrompt()).contains("\"skillsToCover\"").contains("Kafka").contains("Redis");

        mvc.perform(get("/api/analyses/" + s.analysisId()).header("Authorization", s.token()))
                .andExpect(jsonPath("$.proofOfSkill.length()").value(3));
    }

    @Test
    void versionsSaveListDiffAndChain() throws Exception {
        Setup s = setup();
        String v1Body = json.writeValueAsString(Map.of("resumeId", s.resumeId(), "jdId", s.jdId(), "label", "Stripe v1",
                "acceptedRewrites", List.of(
                        Map.of("sourceBulletId", "exp0-b1", "rewritten", "Designed PostgreSQL schemas and containerised services with Docker"),
                        Map.of("sourceBulletId", "proj0-b0", "rewritten", "Built an e-commerce demo with cart and checkout flows"))));
        String v1 = mvc.perform(post("/api/versions").header("Authorization", s.token())
                        .contentType(MediaType.APPLICATION_JSON).content(v1Body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("Stripe v1"))
                .andExpect(jsonPath("$.company").value("Stripe"))
                .andExpect(jsonPath("$.content.experience[0].bullets[1].text")
                        .value("Designed PostgreSQL schemas and containerised services with Docker"))
                .andExpect(jsonPath("$.content.experience[0].bullets[0].text")
                        .value("Built REST APIs in Java and Spring Boot for the order system"))
                .andReturn().getResponse().getContentAsString();
        long v1Id = json.readTree(v1).get("id").asLong();

        // Chain: v2 builds on v1 and changes one more bullet.
        String v2 = mvc.perform(post("/api/versions").header("Authorization", s.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resumeId", s.resumeId(), "jdId", s.jdId(),
                                "label", "Stripe v2", "parentVersionId", v1Id,
                                "acceptedRewrites", List.of(Map.of("sourceBulletId", "exp0-b0",
                                        "rewritten", "Built Java and Spring Boot REST APIs for the order system"))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentVersionId").value(v1Id))
                .andReturn().getResponse().getContentAsString();
        long v2Id = json.readTree(v2).get("id").asLong();

        mvc.perform(get("/api/versions").header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].label").value("Stripe v2"))
                .andExpect(jsonPath("$[0].parentLabel").value("Stripe v1"))
                .andExpect(jsonPath("$[0].changedBullets").value(3))
                .andExpect(jsonPath("$[1].changedBullets").value(2));
        mvc.perform(get("/api/versions?resumeId=" + s.resumeId() + "&jdId=" + s.jdId()).header("Authorization", s.token()))
                .andExpect(jsonPath("$.length()").value(2));

        mvc.perform(get("/api/versions/diff").param("from", "original:" + s.resumeId()).param("to", String.valueOf(v1Id))
                        .header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from.kind").value("ORIGINAL"))
                .andExpect(jsonPath("$.to.label").value("Stripe v1"))
                .andExpect(jsonPath("$.stats.changed").value(2))
                .andExpect(jsonPath("$.stats.unchanged").value(1))
                .andExpect(jsonPath("$.leftText").isNotEmpty());

        mvc.perform(get("/api/versions/diff").param("from", String.valueOf(v1Id)).param("to", String.valueOf(v2Id))
                        .header("Authorization", s.token()))
                .andExpect(jsonPath("$.stats.changed").value(1))
                .andExpect(jsonPath("$.changes[0].bulletId").value("exp0-b0"))
                .andExpect(jsonPath("$.changes[0].type").value("CHANGED"));

        mvc.perform(get("/api/versions/diff").param("from", "latest").param("to", String.valueOf(v1Id))
                        .header("Authorization", s.token()))
                .andExpect(status().isBadRequest());

        // Deleting the parent keeps the child (parent link is cleared).
        mvc.perform(delete("/api/versions/" + v1Id).header("Authorization", s.token())).andExpect(status().isNoContent());
        mvc.perform(get("/api/versions/" + v2Id).header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentVersionId").doesNotExist());
    }

    @Test
    void versionValidation() throws Exception {
        Setup s = setup();
        mvc.perform(post("/api/versions").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resumeId", s.resumeId(), "label", "Bad",
                                "acceptedRewrites", List.of(Map.of("sourceBulletId", "exp5-b5", "rewritten", "x"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown bullet ids: [exp5-b5]"));
        mvc.perform(post("/api/versions").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"label\":\"\",\"acceptedRewrites\":[]}".formatted(s.resumeId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("label"));
    }

    @Test
    void everythingIsScopedToTheOwner() throws Exception {
        Setup alice = setup();
        Setup bob = setup();
        String v = mvc.perform(post("/api/versions").header("Authorization", alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"label\":\"Mine\",\"acceptedRewrites\":[]}".formatted(alice.resumeId())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long versionId = json.readTree(v).get("id").asLong();

        mvc.perform(post("/api/analyses/" + alice.analysisId() + "/rewrites").header("Authorization", bob.token()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/analyses/" + alice.analysisId() + "/proof").header("Authorization", bob.token()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/versions/" + versionId).header("Authorization", bob.token())).andExpect(status().isNotFound());
        mvc.perform(get("/api/versions/diff").param("from", "original:" + alice.resumeId()).param("to", String.valueOf(versionId))
                .header("Authorization", bob.token())).andExpect(status().isNotFound());
        mvc.perform(post("/api/versions").header("Authorization", bob.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"label\":\"x\",\"acceptedRewrites\":[]}".formatted(alice.resumeId())))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/versions").header("Authorization", bob.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"label\":\"x\",\"parentVersionId\":%d,\"acceptedRewrites\":[]}"
                                .formatted(bob.resumeId(), versionId)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/versions").header("Authorization", bob.token())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/versions/" + versionId).header("Authorization", bob.token())).andExpect(status().isNotFound());
    }
}
