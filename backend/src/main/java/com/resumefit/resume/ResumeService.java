package com.resumefit.resume;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.llm.LlmOutputException;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
import com.resumefit.llm.LlmUnavailableException;
import com.resumefit.llm.Prompts;
import com.resumefit.resume.ResumeDtos.ResumeDetail;
import com.resumefit.resume.ResumeDtos.ResumeSummary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Paths;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeService {

    private final ResumeRepository resumes;
    private final TextExtractor extractor;
    private final LlmService llm;
    private final ObjectMapper objectMapper;

    /**
     * Extract text → LLM parse → embedding → save. Nothing is stored unless every step succeeds,
     * and no DB transaction is held open during the (slow) AI calls.
     */
    public ResumeDetail upload(Long userId, MultipartFile file) {
        TextExtractor.Extracted extracted = extractor.extract(file);

        ResumeExtraction extraction = llm.structured(LlmTask.PARSE_RESUME, Prompts.PARSE_RESUME,
                "<document>\n" + llm.truncate(extracted.text()) + "\n</document>", ResumeExtraction.class);
        ParsedResume parsed = ParsedResume.from(extraction);
        if (parsed.isEmpty()) {
            throw new BadRequestException("Couldn't find skills, experience or projects in this file. Is it a resume?");
        }
        float[] embedding = llm.embed(extracted.text());

        Resume resume = new Resume();
        resume.setUserId(userId);
        resume.setFileName(safeFileName(file.getOriginalFilename()));
        resume.setRawText(extracted.text());
        resume.setParsedJson(objectMapper.valueToTree(parsed));
        resume.setEmbedding(embedding);
        resume = resumes.save(resume);
        log.info("resume uploaded id={} user={} chars={} skills={} bullets={}", resume.getId(), userId,
                extracted.text().length(), parsed.skills().size(), parsed.allBullets().size());
        return toDetail(resume, parsed);
    }

    @Transactional(readOnly = true)
    public List<ResumeSummary> list(Long userId) {
        return resumes.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(r -> {
                    ParsedResume p = parsed(r);
                    return new ResumeSummary(r.getId(), r.getFileName(), p.skills().size(), p.experience().size(),
                            p.projects().size(), r.getCreatedAt());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public ResumeDetail get(Long userId, Long id) {
        Resume r = find(userId, id);
        return toDetail(r, parsed(r));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        resumes.delete(find(userId, id));
    }

    /** For other features: the entity, scoped to the user (404 otherwise). */
    public Resume find(Long userId, Long id) {
        return resumes.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Resume", id));
    }

    /** The resume's embedding, computed and stored on first use if it's missing (e.g. seeded data). */
    public float[] embedding(Resume r) {
        if (r.getEmbedding() == null) {
            r.setEmbedding(llm.embed(r.getRawText()));
            resumes.save(r);
            log.info("resume embedding backfilled id={}", r.getId());
        }
        return r.getEmbedding();
    }

    /** Header text sent for backfill: names and contact details sit at the top of a resume. */
    private static final int HEADER_CHARS = 4000;

    /**
     * The parsed resume including contact and summary. Resumes parsed before those fields existed
     * get them extracted once (one small AI call) and stored. If the AI isn't available, the export
     * still works, just without a header.
     */
    public ParsedResume parsedWithHeader(Resume r) {
        ParsedResume p = parsed(r);
        if (p.hasHeader()) return p;
        String top = r.getRawText().length() > HEADER_CHARS ? r.getRawText().substring(0, HEADER_CHARS) : r.getRawText();
        try {
            ResumeHeader h = llm.structured(LlmTask.PARSE_HEADER, Prompts.PARSE_HEADER,
                    "<document>\n" + top + "\n</document>", ResumeHeader.class);
            ParsedResume updated = p.withHeader(h.contact(), h.summary());
            r.setParsedJson(objectMapper.valueToTree(updated));
            resumes.save(r);
            log.info("resume header backfilled id={}", r.getId());
            return updated;
        } catch (LlmUnavailableException | LlmOutputException e) {
            log.warn("resume header backfill skipped id={}: {}", r.getId(), e.getMessage());
            return p.withHeader(Contact.EMPTY, "");
        }
    }

    public ParsedResume parsed(Resume r) {
        try {
            return objectMapper.treeToValue(r.getParsedJson(), ParsedResume.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored resume " + r.getId() + " has unreadable parsed_json", e);
        }
    }

    private ResumeDetail toDetail(Resume r, ParsedResume p) {
        return new ResumeDetail(r.getId(), r.getFileName(), r.getRawText().length(), p, r.getCreatedAt());
    }

    /** Keep only the base name (browsers may send a path) and cap the length. */
    static String safeFileName(String original) {
        if (original == null || original.isBlank()) return "resume";
        String name = Paths.get(original.replace('\\', '/')).getFileName().toString().strip();
        if (name.isEmpty()) return "resume";
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
