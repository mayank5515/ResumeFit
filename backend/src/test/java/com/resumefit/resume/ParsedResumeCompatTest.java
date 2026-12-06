package com.resumefit.resume;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Resumes stored before contact/summary existed must still load. */
class ParsedResumeCompatTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void oldJsonWithoutHeaderLoadsAndReportsNoHeader() throws Exception {
        ParsedResume p = mapper.readValue("""
                {"skills":["Java"],"experience":[],"projects":[],"education":[]}""", ParsedResume.class);
        assertThat(p.hasHeader()).isFalse();
        assertThat(p.contact()).isNull();

        ParsedResume withHeader = p.withHeader(new Contact("A", null, "", " x ", List.of(" ", "l")), null);
        assertThat(withHeader.hasHeader()).isTrue();
        assertThat(withHeader.contact().location()).isEqualTo("x");
        assertThat(withHeader.contact().links()).containsExactly("l");
        assertThat(withHeader.summary()).isEmpty();
    }

    @Test
    void newParsesAlwaysHaveAHeaderEvenIfEmpty() {
        assertThat(ParsedResume.from(new ResumeExtraction(List.of("Java"), List.of(), List.of(), List.of())).hasHeader()).isTrue();
    }

    @Test
    void headerFlagsAreNotSerialized() throws Exception {
        String json = mapper.writeValueAsString(
                ParsedResume.from(new ResumeExtraction(List.of("Java"), List.of(), List.of(), List.of())));
        assertThat(json).doesNotContain("hasHeader", "\"header\"", "details", "\"empty\"");
    }
}
