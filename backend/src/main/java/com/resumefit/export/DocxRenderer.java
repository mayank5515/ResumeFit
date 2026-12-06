package com.resumefit.export;

import com.resumefit.resume.ParsedResume;
import org.apache.poi.xwpf.usermodel.Borders;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A clean single-column Word resume: plain paragraphs and real text (no tables, text boxes or
 * images), which is what applicant tracking systems read most reliably.
 */
@Component
public class DocxRenderer {

    private static final String FONT = "Calibri";
    private static final String MUTED = "555555";

    public byte[] render(ResumeDocument doc) {
        try (XWPFDocument d = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            d.getProperties().getCoreProperties().setTitle(doc.displayName() + " - " + doc.title());
            d.getProperties().getCoreProperties().setCreator("ResumeFit");

            XWPFParagraph name = paragraph(d, 0, 40);
            run(name, doc.displayName(), 20, true, null);
            if (!doc.contact().details().isEmpty()) {
                run(paragraph(d, 0, 160), String.join("  ·  ", doc.contact().details()), 9.5, false, MUTED);
            }

            ParsedResume c = doc.content();
            if (!doc.summary().isEmpty()) {
                heading(d, "Summary");
                run(paragraph(d, 0, 120), doc.summary(), 10.5, false, null);
            }
            if (!c.skills().isEmpty()) {
                heading(d, "Skills");
                run(paragraph(d, 0, 120), String.join(", ", c.skills()), 10.5, false, null);
            }
            if (!c.experience().isEmpty()) {
                heading(d, "Experience");
                for (var e : c.experience()) {
                    XWPFParagraph title = paragraph(d, 80, 20);
                    run(title, join(" · ", e.role(), e.company()), 11, true, null);
                    if (!e.period().isEmpty()) run(title, "   " + e.period(), 10, false, MUTED);
                    e.bullets().forEach(b -> bullet(d, b.text()));
                }
            }
            if (!c.projects().isEmpty()) {
                heading(d, "Projects");
                for (var p : c.projects()) {
                    XWPFParagraph title = paragraph(d, 80, 20);
                    run(title, p.name(), 11, true, null);
                    if (!p.tech().isEmpty()) run(title, "   " + String.join(", ", p.tech()), 10, false, MUTED);
                    p.bullets().forEach(b -> bullet(d, b.text()));
                }
            }
            if (!c.education().isEmpty()) {
                heading(d, "Education");
                c.education().forEach(ed -> run(paragraph(d, 0, 40),
                        join(" · ", ed.degree(), ed.institution(), ed.year()), 10.5, false, null));
            }

            d.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't build the DOCX", e);
        }
    }

    private static void heading(XWPFDocument d, String text) {
        XWPFParagraph p = paragraph(d, 200, 80);
        p.setBorderBottom(Borders.SINGLE);
        run(p, text.toUpperCase(), 11, true, "1E293B");
    }

    private static void bullet(XWPFDocument d, String text) {
        XWPFParagraph p = paragraph(d, 0, 30);
        p.setIndentationLeft(360);
        p.setIndentationHanging(220);
        run(p, "•  " + text, 10.5, false, null);
    }

    private static XWPFParagraph paragraph(XWPFDocument d, int before, int after) {
        XWPFParagraph p = d.createParagraph();
        p.setSpacingBefore(before);
        p.setSpacingAfter(after);
        return p;
    }

    private static void run(XWPFParagraph p, String text, double size, boolean bold, String color) {
        XWPFRun r = p.createRun();
        r.setFontFamily(FONT);
        r.setFontSize(size);
        r.setBold(bold);
        if (color != null) r.setColor(color);
        r.setText(text);
    }

    static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            if (s == null || s.isBlank()) continue;
            if (!sb.isEmpty()) sb.append(sep);
            sb.append(s.strip());
        }
        return sb.toString();
    }
}
