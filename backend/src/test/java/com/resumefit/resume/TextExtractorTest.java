package com.resumefit.resume;

import com.resumefit.common.error.BadRequestException;
import com.resumefit.support.TestDocuments;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextExtractorTest {

    private final TextExtractor extractor = new TextExtractor();

    @Test
    void extractsTextFromPdf() {
        TextExtractor.Extracted e = extractor.extract(TestDocuments.pdf(TestDocuments.RESUME_LINES), "cv.pdf");
        assertThat(e.mediaType()).isEqualTo("application/pdf");
        assertThat(e.text()).contains("Spring Boot").contains("Acme Corp");
    }

    @Test
    void extractsTextFromDocx() {
        TextExtractor.Extracted e = extractor.extract(TestDocuments.docx(TestDocuments.RESUME_LINES), "cv.docx");
        assertThat(e.mediaType()).isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(e.text()).contains("PostgreSQL schemas");
    }

    @Test
    void detectsTypeFromContentNotExtension() {
        byte[] text = String.join("\n", TestDocuments.RESUME_LINES).getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> extractor.extract(text, "renamed.pdf"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Only PDF and DOCX files are supported");
    }

    @Test
    void rejectsDocumentsWithoutReadableText() {
        assertThatThrownBy(() -> extractor.extract(TestDocuments.pdf(List.of("Hi")), "scan.pdf"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("No readable text");
    }

    @Test
    void rejectsCorruptedPdf() {
        byte[] broken = "%PDF-1.7\nthis is not really a pdf".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> extractor.extract(broken, "broken.pdf")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void cleanCollapsesBlankLinesAndTrailingSpaces() {
        assertThat(TextExtractor.clean("a  \r\n\n\n\nb\u00A0c ")).isEqualTo("a\n\nb c");
    }
}
