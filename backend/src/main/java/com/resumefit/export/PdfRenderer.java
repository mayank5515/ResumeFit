package com.resumefit.export;

import com.resumefit.resume.ParsedResume;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A clean single-column A4 PDF with real (selectable, ATS-readable) text. Uses the built-in
 * Helvetica fonts, so characters outside their Latin character set are replaced instead of failing.
 */
@Component
public class PdfRenderer {

    private static final float MARGIN = 50;
    private static final Color TEXT = new Color(0x0F, 0x17, 0x2A);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);

    public byte[] render(ResumeDocument doc) {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDDocumentInformation info = pdf.getDocumentInformation();
            info.setTitle(doc.displayName() + " - " + doc.title());
            info.setCreator("ResumeFit");

            try (Writer w = new Writer(pdf)) {
                w.text(doc.displayName(), Writer.BOLD, 20, TEXT, 0, 6);
                if (!doc.contact().details().isEmpty()) {
                    w.text(String.join("  ·  ", doc.contact().details()), Writer.REGULAR, 9.5f, MUTED, 0, 10);
                }
                ParsedResume c = doc.content();
                if (!doc.summary().isEmpty()) {
                    w.heading("Summary");
                    w.text(doc.summary(), Writer.REGULAR, 10.5f, TEXT, 0, 4);
                }
                if (!c.skills().isEmpty()) {
                    w.heading("Skills");
                    w.text(String.join(", ", c.skills()), Writer.REGULAR, 10.5f, TEXT, 0, 4);
                }
                if (!c.experience().isEmpty()) {
                    w.heading("Experience");
                    for (var e : c.experience()) {
                        w.entry(DocxRenderer.join(" · ", e.role(), e.company()), e.period());
                        e.bullets().forEach(b -> w.bullet(b.text()));
                        w.gap(4);
                    }
                }
                if (!c.projects().isEmpty()) {
                    w.heading("Projects");
                    for (var p : c.projects()) {
                        w.entry(p.name(), String.join(", ", p.tech()));
                        p.bullets().forEach(b -> w.bullet(b.text()));
                        w.gap(4);
                    }
                }
                if (!c.education().isEmpty()) {
                    w.heading("Education");
                    c.education().forEach(ed -> w.text(DocxRenderer.join(" · ", ed.degree(), ed.institution(), ed.year()),
                            Writer.REGULAR, 10.5f, TEXT, 0, 2));
                }
            }
            pdf.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't build the PDF", e);
        }
    }

    /** Minimal flowing-text writer: word wrap, hanging indents and automatic page breaks. */
    private static final class Writer implements AutoCloseable {
        static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

        private final PDDocument pdf;
        private final float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
        private PDPageContentStream cs;
        private float y;

        Writer(PDDocument pdf) throws IOException {
            this.pdf = pdf;
            newPage();
        }

        void heading(String title) {
            gap(10);
            text(title.toUpperCase(), BOLD, 11, TEXT, 0, 2);
            ensure(4);
            try {
                cs.setStrokingColor(new Color(0xCB, 0xD5, 0xE1));
                cs.setLineWidth(0.6f);
                cs.moveTo(MARGIN, y + 2);
                cs.lineTo(MARGIN + width, y + 2);
                cs.stroke();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            gap(6);
        }

        /** Bold title with a muted detail (period / tech) on the same line when it fits. */
        void entry(String title, String detail) {
            String t = safe(title, BOLD);
            String d = detail == null || detail.isBlank() ? "" : "   " + safe(detail.strip(), REGULAR);
            float total = widthOf(t, BOLD, 11) + widthOf(d, REGULAR, 10);
            if (!d.isEmpty() && total <= width) {
                ensure(15);
                write(t, BOLD, 11, TEXT, MARGIN);
                write(d, REGULAR, 10, MUTED, MARGIN + widthOf(t, BOLD, 11));
                y -= 15;
            } else {
                text(title, BOLD, 11, TEXT, 0, 0);
                if (!d.isEmpty()) text(detail.strip(), REGULAR, 10, MUTED, 0, 0);
            }
            gap(2);
        }

        void bullet(String text) {
            float indent = 14;
            List<String> lines = wrap(safe(text, REGULAR), REGULAR, 10.5f, width - indent);
            for (int i = 0; i < lines.size(); i++) {
                ensure(14);
                if (i == 0) write("•", REGULAR, 10.5f, TEXT, MARGIN + 3);
                write(lines.get(i), REGULAR, 10.5f, TEXT, MARGIN + indent);
                y -= 14;
            }
            gap(1);
        }

        void text(String text, PDType1Font font, float size, Color color, float indent, float after) {
            float leading = size * 1.3f;
            for (String line : wrap(safe(text, font), font, size, width - indent)) {
                ensure(leading);
                write(line, font, size, color, MARGIN + indent);
                y -= leading;
            }
            gap(after);
        }

        void gap(float h) {
            y -= h;
        }

        private void write(String s, PDType1Font font, float size, Color color, float x) {
            try {
                cs.beginText();
                cs.setFont(font, size);
                cs.setNonStrokingColor(color);
                cs.newLineAtOffset(x, y - size);
                cs.showText(s);
                cs.endText();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void ensure(float needed) {
            if (y - needed < MARGIN) {
                try {
                    newPage();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }

        private void newPage() throws IOException {
            if (cs != null) cs.close();
            PDPage page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            cs = new PDPageContentStream(pdf, page);
            y = PDRectangle.A4.getHeight() - MARGIN;
        }

        private static List<String> wrap(String text, PDType1Font font, float size, float maxWidth) {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : text.split("\\s+")) {
                if (word.isEmpty()) continue;
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (widthOf(candidate, font, size) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) lines.add(line.toString());
                line.setLength(0);
                // A single word longer than the line (e.g. a long URL) is split by characters.
                String w = word;
                while (widthOf(w, font, size) > maxWidth && w.length() > 1) {
                    int cut = w.length() - 1;
                    while (cut > 1 && widthOf(w.substring(0, cut), font, size) > maxWidth) cut--;
                    lines.add(w.substring(0, cut));
                    w = w.substring(cut);
                }
                line.append(w);
            }
            if (!line.isEmpty()) lines.add(line.toString());
            return lines.isEmpty() ? List.of("") : lines;
        }

        private static float widthOf(String s, PDType1Font font, float size) {
            try {
                return font.getStringWidth(s) / 1000 * size;
            } catch (IOException | IllegalArgumentException e) {
                return s.length() * size * 0.6f;
            }
        }

        /** Replaces characters the built-in font can't encode (emoji, non-Latin scripts) with "?". */
        static String safe(String s, PDType1Font font) {
            StringBuilder sb = new StringBuilder(s.length());
            s.codePoints().forEach(cp -> {
                String ch = new String(Character.toChars(cp));
                if (Character.isWhitespace(cp)) {
                    sb.append(' ');
                    return;
                }
                try {
                    font.encode(ch);
                    sb.append(ch);
                } catch (IOException | IllegalArgumentException e) {
                    sb.append('?');
                }
            });
            return sb.toString();
        }

        @Override
        public void close() throws IOException {
            cs.close();
        }
    }
}
