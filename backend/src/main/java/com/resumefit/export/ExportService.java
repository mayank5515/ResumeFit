package com.resumefit.export;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeService;
import com.resumefit.version.ResumeVersion;
import com.resumefit.version.VersionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ExportService {

    private final ResumeService resumeService;
    private final VersionService versionService;
    private final DocxRenderer docx;
    private final PdfRenderer pdf;
    private final ObjectMapper objectMapper;

    public record ExportedFile(String fileName, String mediaType, byte[] bytes) {}

    /** A saved version: its tailored content, with the header (contact) taken from its resume. */
    public ExportedFile exportVersion(Long userId, Long versionId, ExportFormat format) {
        ResumeVersion v = versionService.find(userId, versionId);
        Resume resume = resumeService.find(userId, v.getResumeId());
        ParsedResume original = resumeService.parsedWithHeader(resume);
        ParsedResume content = read(v);
        String summary = content.summary() != null && !content.summary().isBlank() ? content.summary() : original.summary();
        return render(new ResumeDocument(v.getLabel(), original.contact(), summary, content), format);
    }

    /** The original resume in the same clean template. */
    public ExportedFile exportResume(Long userId, Long resumeId, ExportFormat format) {
        Resume resume = resumeService.find(userId, resumeId);
        ParsedResume p = resumeService.parsedWithHeader(resume);
        return render(new ResumeDocument("Original", p.contact(), p.summary(), p), format);
    }

    private ExportedFile render(ResumeDocument doc, ExportFormat format) {
        byte[] bytes = format == ExportFormat.PDF ? pdf.render(doc) : docx.render(doc);
        return new ExportedFile(fileName(doc.displayName(), doc.title(), format), format.mediaType(), bytes);
    }

    /** "Alex Morgan" + "Stripe v1" → "alex-morgan-stripe-v1.docx": ASCII only, safe in any header or file system. */
    static String fileName(String name, String label, ExportFormat format) {
        String base = slug(name) + "-" + slug(label);
        base = base.replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) base = "resume";
        if (base.length() > 80) base = base.substring(0, 80).replaceAll("-$", "");
        return base + "." + format.extension();
    }

    private static String slug(String s) {
        if (s == null) return "";
        String ascii = Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
        return ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private ParsedResume read(ResumeVersion v) {
        try {
            return objectMapper.treeToValue(v.getContentJson(), ParsedResume.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored version " + v.getId() + " has unreadable content", e);
        }
    }
}
