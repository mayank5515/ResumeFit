package com.resumefit.export;

import com.resumefit.resume.Contact;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeExtraction;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RenderersTest {

    static final Contact CONTACT = new Contact("Alex Morgan", "alex@example.com", "+91 98765 43210", "Pune, India",
            List.of("github.com/alexm"));

    static ParsedResume content(int bulletsPerJob) {
        List<String> bullets = IntStream.range(0, bulletsPerJob)
                .mapToObj(i -> "Built REST APIs in Java and Spring Boot for the order system, release " + i).toList();
        return ParsedResume.from(new ResumeExtraction(
                List.of("Java", "Spring Boot", "PostgreSQL"),
                List.of(new ResumeExtraction.Experience("Acme Retail", "Software Engineer", "2023 - Present", bullets)),
                List.of(new ResumeExtraction.Project("ShopLite", List.of("Cart and checkout with JWT auth"), List.of("React"))),
                List.of(new ResumeExtraction.Education("State Technical University", "B.Tech CS", "2021"))));
    }

    private final ResumeDocument doc = new ResumeDocument("Stripe v1", CONTACT, "Backend engineer.", content(3));

    @Test
    void docxContainsEverySectionAsRealText() throws Exception {
        byte[] bytes = new DocxRenderer().render(doc);
        try (XWPFDocument d = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor ex = new XWPFWordExtractor(d)) {
            String text = ex.getText();
            assertThat(text).contains("Alex Morgan", "alex@example.com", "github.com/alexm", "SUMMARY", "Backend engineer.",
                    "SKILLS", "Java, Spring Boot, PostgreSQL", "EXPERIENCE", "Software Engineer · Acme Retail",
                    "2023 - Present", "•  Built REST APIs in Java", "PROJECTS", "ShopLite", "EDUCATION",
                    "B.Tech CS · State Technical University · 2021");
            assertThat(d.getProperties().getCoreProperties().getTitle()).isEqualTo("Alex Morgan - Stripe v1");
        }
    }

    @Test
    void pdfContainsEverySectionAsSelectableText() throws Exception {
        byte[] bytes = new PdfRenderer().render(doc);
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("Alex Morgan", "alex@example.com", "SUMMARY", "SKILLS", "EXPERIENCE",
                    "Software Engineer · Acme Retail", "Built REST APIs in Java", "PROJECTS", "EDUCATION");
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            assertThat(pdf.getDocumentInformation().getTitle()).isEqualTo("Alex Morgan - Stripe v1");
        }
    }

    @Test
    void longResumeFlowsOntoMorePages() throws Exception {
        byte[] bytes = new PdfRenderer().render(new ResumeDocument("Long", CONTACT, "", content(80)));
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(1);
            assertThat(new PDFTextStripper().getText(pdf)).contains("release 79");
        }
    }

    @Test
    void unsupportedCharactersAndLongWordsDoNotBreakThePdf() throws Exception {
        ParsedResume p = ParsedResume.from(new ResumeExtraction(List.of("Go"),
                List.of(new ResumeExtraction.Experience("Café ✓", "Dev 🚀", "", List.of(
                        "Shipped 日本語 support",
                        "See https://example.com/" + "a".repeat(200)))),
                List.of(), List.of()));
        byte[] bytes = new PdfRenderer().render(new ResumeDocument("U", Contact.EMPTY, "", p));
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("Café").contains("Shipped").contains("aaaa");
        }
    }

    @Test
    void emptyHeaderFallsBackToNeutralTitleAndSkipsEmptySections() throws Exception {
        ParsedResume p = ParsedResume.from(new ResumeExtraction(List.of("Java"), List.of(), List.of(), List.of()));
        byte[] bytes = new DocxRenderer().render(new ResumeDocument("Original", null, null, p));
        try (XWPFDocument d = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor ex = new XWPFWordExtractor(d)) {
            assertThat(ex.getText()).startsWith("Resume").contains("SKILLS").doesNotContain("EXPERIENCE", "SUMMARY");
        }
    }

    @Test
    void fileNamesAreSafeAscii() {
        assertThat(ExportService.fileName("Alex Morgan", "Stripe v1", ExportFormat.DOCX)).isEqualTo("alex-morgan-stripe-v1.docx");
        assertThat(ExportService.fileName("José Ñúñez", "Rôle / \"v2\"", ExportFormat.PDF)).isEqualTo("jose-nunez-role-v2.pdf");
        assertThat(ExportService.fileName("", "", ExportFormat.PDF)).isEqualTo("resume.pdf");
        assertThat(ExportService.fileName("日本", "版", ExportFormat.DOCX)).isEqualTo("resume.docx");
        assertThat(ExportService.fileName("a".repeat(100), "b", ExportFormat.PDF)).hasSize(84);
    }

    @Test
    void formatParsing() {
        assertThat(ExportFormat.parse(null)).isEqualTo(ExportFormat.DOCX);
        assertThat(ExportFormat.parse("PdF")).isEqualTo(ExportFormat.PDF);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ExportFormat.parse("rtf"))
                .hasMessage("format must be docx or pdf");
    }
}
