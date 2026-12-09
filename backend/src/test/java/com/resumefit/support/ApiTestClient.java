package com.resumefit.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small helper for integration tests: register a user, upload a resume, create a JD. */
public record ApiTestClient(MockMvc mvc, ObjectMapper json) {

    public String register() throws Exception {
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s@example.com\",\"password\":\"password123\",\"displayName\":\"T\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(res).get("token").asText();
    }

    public ResultActions uploadRaw(String token) throws Exception {
        return mvc.perform(multipart("/api/resumes")
                .file(new MockMultipartFile("file", "jane.pdf", "application/pdf", TestDocuments.pdf(TestDocuments.RESUME_LINES)))
                .header("Authorization", token));
    }

    public long upload(String token) throws Exception {
        return json.readTree(uploadRaw(token).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("id").asLong();
    }

    public ResultActions createJdRaw(String token, String company, String text) throws Exception {
        return mvc.perform(post("/api/jds").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("company", company, "role", "Backend Engineer", "rawText", text))));
    }

    public long createJd(String token, String company, String text) throws Exception {
        return json.readTree(createJdRaw(token, company, text).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asLong();
    }

    public static String jdText(String company) {
        return "Backend Engineer at " + company + ". You have 3+ years of Java and Spring Boot and experience with Kafka. "
                + "Nice to have: Kubernetes, Redis. You will build backend services and own APIs end to end.";
    }
}
