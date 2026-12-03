package com.resumefit.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmTask;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.support.FakeLlmGateway;
import com.resumefit.support.TestDocuments;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ResumeAnalysisFlowIT extends AbstractIntegrationTest {

    static final String JD_TEXT = """
            Backend Engineer at Stripe. You have 3+ years of Java and Spring Boot and experience with Kafka.
            Nice to have: Kubernetes, Redis. You will build backend services and own APIs end to end.""";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LlmGateway gateway;
    @Autowired ResumeRepository resumeRepository;

    private FakeLlmGateway fake() {
        return (FakeLlmGateway) gateway;
    }

    @BeforeEach
    void resetFake() {
        fake().reset();
    }

    private String token() throws Exception {
        String body = """
                {"email":"%s@example.com","password":"password123","displayName":"T"}""".formatted(UUID.randomUUID());
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(res).get("token").asText();
    }

    private ResultActions upload(String token, String name, byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/resumes")
                .file(new MockMultipartFile("file", name, MediaType.APPLICATION_OCTET_STREAM_VALUE, bytes))
                .header("Authorization", token));
    }

    private long uploadResume(String token) throws Exception {
        String res = upload(token, "jane.pdf", TestDocuments.pdf(TestDocuments.RESUME_LINES))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long createJd(String token) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("company", "Stripe", "role", "Backend Engineer",
                "rawText", JD_TEXT));
        String res = mvc.perform(post("/api/jds").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    @Test
    void uploadParsesWithBulletIdsAndStoresEmbedding() throws Exception {
        String token = token();
        String res = upload(token, "C:\\fakepath\\jane.pdf", TestDocuments.pdf(TestDocuments.RESUME_LINES))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("jane.pdf"))
                .andExpect(jsonPath("$.parsed.skills.length()").value(5))
                .andExpect(jsonPath("$.parsed.experience[0].company").value("Acme Corp"))
                .andExpect(jsonPath("$.parsed.experience[0].bullets[0].id").value("exp0-b0"))
                .andExpect(jsonPath("$.parsed.experience[0].bullets[1].id").value("exp0-b1"))
                .andExpect(jsonPath("$.parsed.projects[0].bullets[0].id").value("proj0-b0"))
                .andExpect(jsonPath("$.parsed.empty").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(res).get("id").asLong();

        assertThat(resumeRepository.findById(id).orElseThrow().getEmbedding()).hasSize(1536);
        // The extracted PDF text, not the file bytes, is what the model saw — wrapped as untrusted data.
        assertThat(fake().requests().get(0).userPrompt()).startsWith("<document>").contains("Acme Corp");

        mvc.perform(get("/api/resumes").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].skillCount").value(5));
        mvc.perform(get("/api/resumes/" + id).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parsed.skills[0]").value("Java"));
    }

    @Test
    void docxUploadWorksToo() throws Exception {
        upload(token(), "jane.docx", TestDocuments.docx(TestDocuments.RESUME_LINES))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("jane.docx"));
    }

    @Test
    void unsupportedAndEmptyFilesAreRejected() throws Exception {
        String token = token();
        upload(token, "cv.txt", String.join("\n", TestDocuments.RESUME_LINES).getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only PDF and DOCX files are supported"));
        upload(token, "empty.pdf", new byte[0])
                .andExpect(status().isBadRequest());
        assertThat(fake().requests()).isEmpty(); // nothing reached the AI
    }

    @Test
    void jdIsParsedAndCleaned() throws Exception {
        String token = token();
        long jdId = createJd(token);
        mvc.perform(get("/api/jds/" + jdId).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parsed.seniority").value("MID"))
                .andExpect(jsonPath("$.parsed.mustHave.length()").value(3))
                // "Java" was in both lists in the fake answer; it's removed from niceToHave.
                .andExpect(jsonPath("$.parsed.niceToHave.length()").value(2));
    }

    @Test
    void jdValidation() throws Exception {
        mvc.perform(post("/api/jds").header("Authorization", token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"\",\"role\":\"Dev\",\"rawText\":\"too short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));
    }

    @Test
    void analysisCombinesScoresAndReconcilesSkills() throws Exception {
        String token = token();
        long resumeId = uploadResume(token);
        long jdId = createJd(token);

        String res = mvc.perform(post("/api/analyses").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jdId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resume.fileName").value("jane.pdf"))
                .andExpect(jsonPath("$.jd.company").value("Stripe"))
                .andExpect(jsonPath("$.llmScore").value(72.0))
                .andExpect(jsonPath("$.rubric.mustHaveCoverage").value(67))
                .andExpect(jsonPath("$.matched[0]").value("Java"))
                .andExpect(jsonPath("$.matched[1]").value("Spring Boot"))
                .andExpect(jsonPath("$.matched.length()").value(2))
                .andExpect(jsonPath("$.weak[0].skill").value("Redis"))
                .andExpect(jsonPath("$.missing[0].skill").value("Kafka"))
                .andExpect(jsonPath("$.missing[0].priority").value("MUST"))
                .andExpect(jsonPath("$.missing[1].skill").value("Kubernetes"))
                .andExpect(jsonPath("$.missing[1].priority").value("NICE"))
                .andExpect(jsonPath("$.summary").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        JsonNode a = json.readTree(res);
        BigDecimal expected = BigDecimal.valueOf(0.4 * a.get("embeddingScore").asDouble() + 0.6 * a.get("llmScore").asDouble())
                .setScale(2, RoundingMode.HALF_UP);
        assertThat(a.get("score").decimalValue()).isEqualByComparingTo(expected);
        assertThat(a.get("embeddingScore").asDouble()).isBetween(0.0, 100.0);

        long analysisId = a.get("id").asLong();
        mvc.perform(get("/api/analyses/" + analysisId).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(a.get("score").asDouble()))
                .andExpect(jsonPath("$.weak[0].skill").value("Redis"));
        mvc.perform(get("/api/analyses").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(analysisId))
                .andExpect(jsonPath("$[0].company").value("Stripe"))
                .andExpect(jsonPath("$[0].resumeFileName").value("jane.pdf"));
    }

    @Test
    void analysisWithInlineJdCreatesTheJd() throws Exception {
        String token = token();
        long resumeId = uploadResume(token);
        String body = json.writeValueAsString(java.util.Map.of("resumeId", resumeId,
                "jd", java.util.Map.of("company", "Atlassian", "role", "Java Developer", "rawText", JD_TEXT)));
        mvc.perform(post("/api/analyses").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jd.company").value("Atlassian"));
        mvc.perform(get("/api/jds").header("Authorization", token))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].role").value("Java Developer"));
    }

    @Test
    void analysisNeedsExactlyOneJdSource() throws Exception {
        String token = token();
        mvc.perform(post("/api/analyses").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("jdProvided"));
    }

    @Test
    void invalidGapOutputIsRetriedOnce() throws Exception {
        String token = token();
        long resumeId = uploadResume(token);
        long jdId = createJd(token);
        fake().enqueue(LlmTask.GAP_ANALYSIS, FakeLlmGateway.GAP_JSON.replace("\"llmScore\":72", "\"llmScore\":720"));

        mvc.perform(post("/api/analyses").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jdId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.llmScore").value(72.0));
        assertThat(fake().requests().stream().filter(r -> r.task() == LlmTask.GAP_ANALYSIS)).hasSize(2);
    }

    @Test
    void persistentlyInvalidOutputIs502AndNothingIsSaved() throws Exception {
        String token = token();
        fake().enqueue(LlmTask.PARSE_RESUME, "garbage", "{\"still\":\"wrong\"}");
        upload(token, "jane.pdf", TestDocuments.pdf(TestDocuments.RESUME_LINES))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("The AI returned an unusable answer. Try again."));
        mvc.perform(get("/api/resumes").header("Authorization", token)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void everythingIsScopedToTheOwner() throws Exception {
        String alice = token();
        String bob = token();
        long resumeId = uploadResume(alice);
        long jdId = createJd(alice);
        String res = mvc.perform(post("/api/analyses").header("Authorization", alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jdId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long analysisId = json.readTree(res).get("id").asLong();

        mvc.perform(get("/api/resumes/" + resumeId).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/jds/" + jdId).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/analyses/" + analysisId).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/resumes/" + resumeId).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(post("/api/analyses").header("Authorization", bob).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jdId)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/resumes").header("Authorization", bob)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/analyses").header("Authorization", bob)).andExpect(jsonPath("$.length()").value(0));

        // Owner can delete; analyses of that resume go with it (FK cascade).
        mvc.perform(delete("/api/resumes/" + resumeId).header("Authorization", alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/analyses/" + analysisId).header("Authorization", alice)).andExpect(status().isNotFound());
    }

    @Test
    void aiEndpointsNeedAuth() throws Exception {
        mvc.perform(get("/api/resumes")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/analyses").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
