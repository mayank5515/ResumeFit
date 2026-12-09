package com.resumefit.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmTask;
import com.resumefit.support.ApiTestClient;
import com.resumefit.support.FakeLlmGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class MarketFlowIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired LlmGateway gateway;

    private ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mvc, json);
        ((FakeLlmGateway) gateway).reset();
    }

    /** Three JDs with different skills, so frequencies differ. */
    private List<Long> threeJds(String token) throws Exception {
        FakeLlmGateway fake = (FakeLlmGateway) gateway;
        fake.enqueue(LlmTask.PARSE_JD,
                "{\"role\":\"Backend\",\"seniority\":\"MID\",\"mustHave\":[\"Java\",\"Spring Boot\",\"Kafka\"],\"niceToHave\":[\"Kubernetes\"],\"responsibilities\":[]}",
                "{\"role\":\"Backend\",\"seniority\":\"SENIOR\",\"mustHave\":[\"java\",\"SpringBoot\"],\"niceToHave\":[\"k8s\",\"AWS\"],\"responsibilities\":[]}",
                "{\"role\":\"Backend\",\"seniority\":\"MID\",\"mustHave\":[\"JAVA\",\"Kafka\"],\"niceToHave\":[\"Docker\"],\"responsibilities\":[]}");
        return List.of(api.createJd(token, "Stripe", ApiTestClient.jdText("Stripe")),
                api.createJd(token, "Atlassian", ApiTestClient.jdText("Atlassian")),
                api.createJd(token, "Zomato", ApiTestClient.jdText("Zomato")));
    }

    private String body(long resumeId, List<Long> jdIds) throws Exception {
        return json.writeValueAsString(Map.of("resumeId", resumeId, "jdIds", jdIds));
    }

    @Test
    void reportNormalizesSkillsCountsFrequencyAndCoverageWithoutAnyAiCall() throws Exception {
        String token = api.register();
        long resumeId = api.upload(token);
        List<Long> jds = threeJds(token);
        int aiCallsBefore = ((FakeLlmGateway) gateway).requests().size();

        String res = mvc.perform(post("/api/market-reports").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(resumeId, jds)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalJds").value(3))
                .andExpect(jsonPath("$.jds.length()").value(3))
                .andExpect(jsonPath("$.resume.fileName").value("jane.pdf"))
                .andExpect(jsonPath("$.skills[0].skill").value("java"))
                .andExpect(jsonPath("$.skills[0].frequency").value(100.0))
                .andExpect(jsonPath("$.skills[0].covered").value(true))
                // kafka and spring boot tie (2 of 3, both must-have): alphabetical order breaks the tie
                .andExpect(jsonPath("$.skills[1].skill").value("kafka"))
                .andExpect(jsonPath("$.skills[1].frequency").value(66.7))
                .andExpect(jsonPath("$.skills[1].covered").value(false))
                .andExpect(jsonPath("$.skills[2].skill").value("spring boot"))
                .andExpect(jsonPath("$.skills[2].count").value(2))
                .andExpect(jsonPath("$.skills[2].covered").value(true))
                .andExpect(jsonPath("$.skills[3].skill").value("kubernetes"))
                .andExpect(jsonPath("$.summary.topMissing[0]").value("kafka"))
                .andReturn().getResponse().getContentAsString();
        assertThat(((FakeLlmGateway) gateway).requests()).hasSize(aiCallsBefore);
        long id = json.readTree(res).get("id").asLong();

        mvc.perform(get("/api/market-reports").header("Authorization", token))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].jdCount").value(3))
                .andExpect(jsonPath("$[0].topSkills[0]").value("java"));
        mvc.perform(get("/api/market-reports/" + id).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills.length()").value(json.readTree(res).get("skills").size()));

        // Deleting a JD later keeps the report readable.
        mvc.perform(delete("/api/jds/" + jds.get(0)).header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/market-reports/" + id).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jds.length()").value(2))
                .andExpect(jsonPath("$.totalJds").value(3));

        mvc.perform(delete("/api/market-reports/" + id).header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/market-reports/" + id).header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void needsThreeToTenDistinctOwnJds() throws Exception {
        String token = api.register();
        long resumeId = api.upload(token);
        List<Long> jds = threeJds(token);

        mvc.perform(post("/api/market-reports").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(resumeId, jds.subList(0, 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value("pick between 3 and 10 job descriptions"));
        mvc.perform(post("/api/market-reports").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(resumeId, List.of(jds.get(0), jds.get(0), jds.get(1)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Pick 3 to 10 different job descriptions (no duplicates)"));
        mvc.perform(post("/api/market-reports").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(resumeId, List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L))))
                .andExpect(status().isBadRequest());

        String other = api.register();
        long otherJd = api.createJd(other, "Other", ApiTestClient.jdText("Other"));
        mvc.perform(post("/api/market-reports").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(resumeId, List.of(jds.get(0), jds.get(1), otherJd))))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/market-reports").header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                        .content(body(resumeId, jds)))
                .andExpect(status().isNotFound());
    }

    @Test
    void dashboardAggregatesEverythingInOneCall() throws Exception {
        String token = api.register();
        mvc.perform(get("/api/dashboard").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.analyses").value(0))
                .andExpect(jsonPath("$.counts.averageScore").doesNotExist())
                .andExpect(jsonPath("$.aiQuota.limit").value(1000));

        long resumeId = api.upload(token);
        List<Long> jds = threeJds(token);
        mvc.perform(post("/api/analyses").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"resumeId\":%d,\"jdId\":%d}".formatted(resumeId, jds.get(0)))).andExpect(status().isCreated());
        mvc.perform(post("/api/market-reports").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(body(resumeId, jds))).andExpect(status().isCreated());
        mvc.perform(post("/api/versions").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"resumeId\":%d,\"label\":\"v1\",\"acceptedRewrites\":[]}".formatted(resumeId)))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/dashboard").header("Authorization", token))
                .andExpect(jsonPath("$.counts.resumes").value(1))
                .andExpect(jsonPath("$.counts.jobDescriptions").value(3))
                .andExpect(jsonPath("$.counts.analyses").value(1))
                .andExpect(jsonPath("$.counts.versions").value(1))
                .andExpect(jsonPath("$.counts.marketReports").value(1))
                .andExpect(jsonPath("$.counts.averageScore").isNumber())
                .andExpect(jsonPath("$.recentAnalyses[0].company").value("Stripe"))
                .andExpect(jsonPath("$.recentVersions[0].label").value("v1"))
                .andExpect(jsonPath("$.recentMarketReports[0].jdCount").value(3))
                // 1 upload + 3 JDs + 1 analysis = 5 AI requests used
                .andExpect(jsonPath("$.aiQuota.remaining").value(995));
    }
}
