package com.resumefit.resume;

import com.resumefit.common.error.BadRequestException;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Detects the real file type from its bytes (not the extension or the client's Content-Type) and
 * extracts plain text with Apache Tika. Only PDF and DOCX are accepted.
 */
@Component
public class TextExtractor {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    static final int MIN_TEXT_CHARS = 100;
    private static final int MAX_TEXT_CHARS = 200_000;

    private static final Map<String, String> ALLOWED = Map.of(
            "application/pdf", "PDF",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX");

    private static final Pattern MANY_BLANK_LINES = Pattern.compile("\\n{3,}");
    private static final Pattern TRAILING_SPACES = Pattern.compile("[ \\t\\x0B\\f\\r]+\\n");

    private final Tika tika = new Tika();

    public TextExtractor() {
        tika.setMaxStringLength(MAX_TEXT_CHARS);
    }

    public record Extracted(String text, String mediaType) {}

    public Extracted extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Choose a PDF or DOCX file to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("File is larger than 5 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Couldn't read the uploaded file");
        }
        return extract(bytes, file.getOriginalFilename());
    }

    Extracted extract(byte[] bytes, String fileName) {
        String mediaType = tika.detect(bytes, fileName);
        if (!ALLOWED.containsKey(mediaType)) {
            throw new BadRequestException("Only PDF and DOCX files are supported");
        }
        String text;
        try {
            text = tika.parseToString(new ByteArrayInputStream(bytes));
        } catch (TikaException | IOException e) {
            throw new BadRequestException("Couldn't read this " + ALLOWED.get(mediaType)
                    + ". It may be damaged or password-protected.");
        }
        String cleaned = clean(text);
        if (cleaned.length() < MIN_TEXT_CHARS) {
            throw new BadRequestException("No readable text found. If this is a scanned PDF, upload a text-based PDF or a DOCX.");
        }
        return new Extracted(cleaned, mediaType);
    }

    static String clean(String text) {
        String t = text.replace("\r\n", "\n").replace(' ', ' ');
        t = TRAILING_SPACES.matcher(t).replaceAll("\n");
        t = MANY_BLANK_LINES.matcher(t).replaceAll("\n\n");
        return t.strip();
    }
}
