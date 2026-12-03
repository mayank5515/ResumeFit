package com.resumefit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.auth.User;
import com.resumefit.auth.UserRepository;
import com.resumefit.market.MarketReport;
import com.resumefit.market.MarketReportRepository;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves the jsonb, vector(1536) and bigint[] mappings round-trip through real Postgres. */
class SchemaIT extends AbstractIntegrationTest {

    @Autowired UserRepository users;
    @Autowired ResumeRepository resumes;
    @Autowired MarketReportRepository reports;
    @Autowired ObjectMapper json;

    @Test
    void entitiesRoundTripAndAreUserScoped() throws Exception {
        User owner = newUser();
        User other = newUser();

        float[] embedding = new float[1536];
        embedding[0] = 0.5f;
        embedding[1535] = -0.25f;
        Resume r = new Resume();
        r.setUserId(owner.getId());
        r.setFileName("cv.pdf");
        r.setRawText("Java developer");
        r.setParsedJson(json.readTree("{\"skills\":[\"java\"]}"));
        r.setEmbedding(embedding);
        Long id = resumes.saveAndFlush(r).getId();

        Resume loaded = resumes.findByIdAndUserId(id, owner.getId()).orElseThrow();
        assertThat(loaded.getParsedJson().get("skills").get(0).asText()).isEqualTo("java");
        assertThat(loaded.getEmbedding()).hasSize(1536);
        assertThat(loaded.getEmbedding()[1535]).isEqualTo(-0.25f);
        assertThat(loaded.getCreatedAt()).isNotNull();

        assertThat(resumes.findByIdAndUserId(id, other.getId())).isEmpty();

        MarketReport m = new MarketReport();
        m.setUserId(owner.getId());
        m.setJdIds(new Long[]{1L, 2L, 3L});
        m.setSkillFrequencyJson(json.readTree("[]"));
        Long reportId = reports.saveAndFlush(m).getId();
        assertThat(reports.findByIdAndUserId(reportId, owner.getId()).orElseThrow().getJdIds())
                .containsExactly(1L, 2L, 3L);
    }

    private User newUser() {
        User u = new User();
        u.setEmail(UUID.randomUUID() + "@example.com");
        u.setDisplayName("U");
        u.setPasswordHash("x");
        return users.saveAndFlush(u);
    }
}
