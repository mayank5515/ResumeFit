package com.resumefit.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.support.ApiTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Own Spring context with a tiny limit (3 per hour) so the 4th AI request is rejected. */
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.rate-limit.ai-requests-per-hour=3")
class RateLimitIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mvc, json);
    }

    @Test
    void fourthAiRequestInAnHourIs429WithRetryAfter() throws Exception {
        String token = api.register();
        api.uploadRaw(token).andExpect(status().isCreated())
                .andExpect(header().string("X-RateLimit-Limit", "3"))
                .andExpect(header().string("X-RateLimit-Remaining", "2"));
        api.createJdRaw(token, "A", ApiTestClient.jdText("A")).andExpect(header().string("X-RateLimit-Remaining", "1"));
        // Rejected input still counts: the quota protects AI spend, so it can't be gamed with bad requests.
        api.createJdRaw(token, "", "too short").andExpect(status().isBadRequest())
                .andExpect(header().string("X-RateLimit-Remaining", "0"));

        api.createJdRaw(token, "B", ApiTestClient.jdText("B"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message", containsString("You've used your 3 AI requests for this hour")))
                .andExpect(jsonPath("$.path").value("/api/jds"));

        mvc.perform(get("/api/quota").header("Authorization", token))
                .andExpect(jsonPath("$.limit").value(3))
                .andExpect(jsonPath("$.remaining").value(0))
                .andExpect(jsonPath("$.secondsUntilNext").isNumber());
    }

    @Test
    void nonAiEndpointsAndOtherUsersAreUnaffected() throws Exception {
        String token = api.register();
        for (int i = 0; i < 3; i++) api.createJdRaw(token, "X" + i, ApiTestClient.jdText("X" + i));
        api.createJdRaw(token, "Y", ApiTestClient.jdText("Y")).andExpect(status().isTooManyRequests());

        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/api/jds").header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("X-RateLimit-Remaining"));
        }
        String other = api.register();
        api.createJdRaw(other, "Z", ApiTestClient.jdText("Z")).andExpect(status().isCreated());
    }

    @Test
    void unauthenticatedRequestsGet401NotAQuotaError() throws Exception {
        mvc.perform(get("/api/quota")).andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/jds")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
