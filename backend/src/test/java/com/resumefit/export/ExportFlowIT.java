package com.resumefit.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.AbstractIntegrationTest;
import com.resumefit.llm.LlmGateway;
import com.resumefit.llm.LlmTask;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.support.FakeLlmGateway;
import com.resumefit.support.TestDocuments;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ExportFlowIT extends AbstractIntegrationTest {

    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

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
        String reg = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s@example.com\",\"password\":\"password123\",\"displayName\":\"T\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(reg).get("token").asText();
    }

    private long upload(String token) throws Exception {
        String res = mvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "jane.pdf", "application/pdf", TestDocuments.pdf(TestDocuments.RESUME_LINES)))
                        .header("Authorization", token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parsed.contact.name").value("Jane Developer"))
                .andExpect(jsonPath("$.parsed.summary").value("Backend engineer who likes clean APIs."))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long saveVersion(String token, long resumeId) throws Exception {
        String res = mvc.perform(post("/api/versions").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resumeId", resumeId, "label", "Stripe v1",
                                "acceptedRewrites", List.of(Map.of("sourceBulletId", "exp0-b1",
                                        "rewritten", "Designed PostgreSQL schemas and containerised services with Docker"))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private static String docxText(MvcResult r) throws Exception {
        try (XWPFDocument d = new XWPFDocument(new ByteArrayInputStream(r.getResponse().getContentAsByteArray()));
             XWPFWordExtractor ex = new XWPFWordExtractor(d)) {
            return ex.getText();
        }
    }

    @Test
    void versionDownloadsAsDocxWithTheAcceptedRewriteAndTheHeader() throws Exception {
        String token = token();
        long versionId = saveVersion(token, upload(token));

        MvcResult r = mvc.perform(get("/api/versions/" + versionId + "/export").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", DOCX))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment; filename=\"jane-developer-stripe-v1.docx\"")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();
        assertThat(docxText(r))
                .contains("Jane Developer", "jane@example.com", "Backend engineer who likes clean APIs.")
                .contains("Designed PostgreSQL schemas and containerised services with Docker")
                .doesNotContain("Designed PostgreSQL schemas and ran services with Docker");
    }

    @Test
    void versionAndOriginalDownloadAsPdf() throws Exception {
        String token = token();
        long resumeId = upload(token);
        long versionId = saveVersion(token, resumeId);

        MvcResult v = mvc.perform(get("/api/versions/" + versionId + "/export?format=pdf").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn();
        try (PDDocument pdf = Loader.loadPDF(v.getResponse().getContentAsByteArray())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Jane Developer").contains("containerised services");
        }

        MvcResult o = mvc.perform(get("/api/resumes/" + resumeId + "/export?format=pdf").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("jane-developer-original.pdf")))
                .andReturn();
        try (PDDocument pdf = Loader.loadPDF(o.getResponse().getContentAsByteArray())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("ran services with Docker");
        }
    }

    @Test
    void oldResumeWithoutHeaderGetsItExtractedOnceAndStored() throws Exception {
        String token = token();
        long resumeId = upload(token);
        // Simulate a resume stored before contact/summary existed.
        Resume r = resumeRepository.findById(resumeId).orElseThrow();
        r.setParsedJson(json.readTree("""
                {"skills":["Java"],"experience":[{"company":"Acme","role":"Dev","period":"",
                  "bullets":[{"id":"exp0-b0","text":"Built things"}]}],"projects":[],"education":[]}"""));
        resumeRepository.save(r);
        fake().reset();

        MvcResult first = mvc.perform(get("/api/resumes/" + resumeId + "/export").header("Authorization", token))
                .andExpect(status().isOk()).andReturn();
        assertThat(docxText(first)).contains("Jane Developer").contains("Built things");
        assertThat(fake().requests()).extracting(x -> x.task()).containsExactly(LlmTask.PARSE_HEADER);
        assertThat(fake().requests().get(0).userPrompt()).startsWith("<document>");

        mvc.perform(get("/api/resumes/" + resumeId + "/export").header("Authorization", token)).andExpect(status().isOk());
        assertThat(fake().requests()).hasSize(1); // stored: no second AI call
        mvc.perform(get("/api/resumes/" + resumeId).header("Authorization", token))
                .andExpect(jsonPath("$.parsed.contact.name").value("Jane Developer"));
    }

    @Test
    void badFormatUnknownIdsAndOtherUsersAreRejected() throws Exception {
        String alice = token();
        String bob = token();
        long resumeId = upload(alice);
        long versionId = saveVersion(alice, resumeId);

        mvc.perform(get("/api/versions/" + versionId + "/export?format=rtf").header("Authorization", alice))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("format must be docx or pdf"));
        mvc.perform(get("/api/versions/999999/export").header("Authorization", alice)).andExpect(status().isNotFound());
        mvc.perform(get("/api/versions/" + versionId + "/export").header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/resumes/" + resumeId + "/export").header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/resumes/" + resumeId + "/export")).andExpect(status().isUnauthorized());
    }
}
