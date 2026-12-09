package com.resumefit.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.auth.UserRepository;
import com.resumefit.jd.JobDescriptionRepository;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmTask;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.support.FakeLlmGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Own context with seeding switched on, exactly as SEED_DEMO_DATA=true would do. */
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.seed.enabled=true",
        "app.seed.email=seed-demo@resumefit.dev",
        "app.seed.password=demo-password-123"})
class DemoDataSeederIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DemoDataSeeder seeder;
    @Autowired UserRepository users;
    @Autowired ResumeRepository resumes;
    @Autowired JobDescriptionRepository jds;
    @Autowired LlmGateway gateway;

    private String login() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"seed-demo@resumefit.dev\",\"password\":\"demo-password-123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(res).get("token").asText();
    }

    @Test
    void demoAccountHasResumeThreeJdsAndAMarketReportWithoutAnyAiCall() throws Exception {
        String token = login();
        mvc.perform(get("/api/resumes").header("Authorization", token))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("alex-morgan-resume.pdf"))
                .andExpect(jsonPath("$[0].skillCount").value(9));
        mvc.perform(get("/api/jds").header("Authorization", token))
                .andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/market-reports").header("Authorization", token))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].jdCount").value(3))
                .andExpect(jsonPath("$[0].topSkills[0]").value("java"));
        mvc.perform(get("/api/dashboard").header("Authorization", token))
                .andExpect(jsonPath("$.counts.jobDescriptions").value(3))
                .andExpect(jsonPath("$.counts.marketReports").value(1));

        long resumeId = resumes.findAll().stream()
                .filter(r -> r.getFileName().equals("alex-morgan-resume.pdf")).findFirst().orElseThrow().getId();
        mvc.perform(get("/api/resumes/" + resumeId).header("Authorization", token))
                .andExpect(jsonPath("$.parsed.contact.name").value("Alex Morgan"))
                .andExpect(jsonPath("$.parsed.experience[0].bullets[0].id").value("exp0-b0"));
    }

    @Test
    void runningTheSeederAgainChangesNothing() throws Exception {
        long usersBefore = users.count();
        long jdsBefore = jds.count();
        seeder.run(null);
        assertThat(users.count()).isEqualTo(usersBefore);
        assertThat(jds.count()).isEqualTo(jdsBefore);
    }

    @Test
    void firstAnalysisOnSeededDataComputesTheMissingEmbeddings() throws Exception {
        String token = login();
        var resume = resumes.findAll().stream().filter(r -> r.getFileName().equals("alex-morgan-resume.pdf")).findFirst().orElseThrow();
        var jd = jds.findAll().stream().filter(j -> j.getUserId().equals(resume.getUserId())).findFirst().orElseThrow();
        FakeLlmGateway fake = (FakeLlmGateway) gateway;
        fake.reset();

        mvc.perform(post("/api/analyses").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resume.getId(), jd.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.embeddingScore").isNumber());

        assertThat(resumes.findById(resume.getId()).orElseThrow().getEmbedding()).hasSize(1536);
        assertThat(jds.findById(jd.getId()).orElseThrow().getEmbedding()).hasSize(1536);
        assertThat(fake.requests()).extracting(r -> r.task()).containsExactly(LlmTask.GAP_ANALYSIS);
    }
}
