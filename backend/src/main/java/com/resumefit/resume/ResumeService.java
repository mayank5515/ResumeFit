package com.resumefit.resume;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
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
