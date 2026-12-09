package com.resumefit.jd;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.jd.JdDtos.CreateJdRequest;
import com.resumefit.jd.JdDtos.JdDetail;
import com.resumefit.jd.JdDtos.JdSummary;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
import com.resumefit.llm.Prompts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class JdService {

    private final JobDescriptionRepository jds;
    private final LlmService llm;
    private final ObjectMapper objectMapper;

    /** LLM parse → embedding → save. Nothing is stored if either AI step fails. */
    public JobDescription create(Long userId, CreateJdRequest req) {
        String text = req.rawText().strip();
        ParsedJd parsed = llm.structured(LlmTask.PARSE_JD, Prompts.PARSE_JD,
                "<document>\n" + llm.truncate(text) + "\n</document>", ParsedJd.class).cleaned();
        if (parsed.mustHave().isEmpty() && parsed.niceToHave().isEmpty()) {
            throw new BadRequestException("Couldn't find any skills or requirements in this job description.");
        }
        float[] embedding = llm.embed(text);

        JobDescription jd = new JobDescription();
        jd.setUserId(userId);
        jd.setCompany(req.company().strip());
        jd.setRole(req.role().strip());
        jd.setRawText(text);
        jd.setParsedJson(objectMapper.valueToTree(parsed));
        jd.setEmbedding(embedding);
        jd = jds.save(jd);
        log.info("jd created id={} user={} must={} nice={}", jd.getId(), userId, parsed.mustHave().size(),
                parsed.niceToHave().size());
        return jd;
    }

    public JdDetail createAndDescribe(Long userId, CreateJdRequest req) {
        return toDetail(create(userId, req));
    }

    @Transactional(readOnly = true)
    public List<JdSummary> list(Long userId) {
        return jds.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(jd -> {
                    ParsedJd p = parsed(jd);
                    return new JdSummary(jd.getId(), jd.getCompany(), jd.getRole(), p.seniority(),
                            p.mustHave().size(), p.niceToHave().size(), jd.getCreatedAt());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public JdDetail get(Long userId, Long id) {
        return toDetail(find(userId, id));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        jds.delete(find(userId, id));
    }

    public JobDescription find(Long userId, Long id) {
        return jds.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Job description", id));
    }

    /** The JD's embedding, computed and stored on first use if it's missing (e.g. seeded data). */
    public float[] embedding(JobDescription jd) {
        if (jd.getEmbedding() == null) {
            jd.setEmbedding(llm.embed(jd.getRawText()));
            jds.save(jd);
            log.info("jd embedding backfilled id={}", jd.getId());
        }
        return jd.getEmbedding();
    }

    public ParsedJd parsed(JobDescription jd) {
        try {
            return objectMapper.treeToValue(jd.getParsedJson(), ParsedJd.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored JD " + jd.getId() + " has unreadable parsed_json", e);
        }
    }

    private JdDetail toDetail(JobDescription jd) {
        return new JdDetail(jd.getId(), jd.getCompany(), jd.getRole(), jd.getRawText(), parsed(jd), jd.getCreatedAt());
    }
}
