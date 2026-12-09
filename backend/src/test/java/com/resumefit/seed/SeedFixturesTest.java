package com.resumefit.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The seed files load, match the app's records, and only use fictional companies. */
class SeedFixturesTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void resumeFixtureParsesWithHeaderAndBulletIds() throws Exception {
        ResumeExtraction x = mapper.readValue(new ClassPathResource("seed/demo-resume.json").getInputStream(), ResumeExtraction.class);
        ParsedResume p = ParsedResume.from(x);
        assertThat(p.hasHeader()).isTrue();
        assertThat(p.contact().name()).isEqualTo("Alex Morgan");
        assertThat(p.allBullets()).hasSize(8);
        assertThat(new String(new ClassPathResource("seed/demo-resume.txt").getInputStream().readAllBytes()))
                .contains("Acme Retail", "ShopLite");
    }

    @Test
    void threeFictionalJobDescriptions() throws Exception {
        List<DemoDataSeeder.SeedJd> jds = mapper.readValue(new ClassPathResource("seed/demo-jds.json").getInputStream(),
                new TypeReference<>() {});
        assertThat(jds).hasSize(3);
        assertThat(jds).allSatisfy(j -> {
            assertThat(j.rawText()).contains("fictional company");
            assertThat(j.parsed().mustHave()).isNotEmpty();
            assertThat(j.rawText().length()).isBetween(50, 20_000);
        });
    }
}
