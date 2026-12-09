package com.resumefit.rewrite;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.analysis.Analysis;
import com.resumefit.analysis.AnalysisService;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.jd.JdService;
import com.resumefit.jd.ParsedJd;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
import com.resumefit.llm.Prompts;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeService;
import com.resumefit.rewrite.RewriteDtos.RewritesResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RewriteService {

    /** Upper bound per call: keeps the prompt and the answer a sensible size. */
    public static final int MAX_BULLETS = 30;

    private final AnalysisService analysisService;
    private final ResumeService resumeService;
    private final JdService jdService;
    private final LlmService llm;
    private final ObjectMapper objectMapper;

    /**
     * Rewrites the resume's bullets for the analysis' JD and stores the result on the analysis
     * (replacing earlier rewrites). {@code original} is filled from the stored resume and every
     * rewrite gets Java's own unsupported-claim check on top of what the model reports.
     */
    public RewritesResponse generate(Long userId, Long analysisId, List<String> bulletIds) {
        return generate(userId, analysisId, bulletIds, false);
    }

    /** @param regenerate skip the cached answer and ask the model again */
    public RewritesResponse generate(Long userId, Long analysisId, List<String> bulletIds, boolean regenerate) {
        Analysis analysis = analysisService.find(userId, analysisId);
        ParsedResume resume = resumeService.parsed(resumeService.find(userId, analysis.getResumeId()));
        ParsedJd jd = jdService.parsed(jdService.find(userId, analysis.getJdId()));

        List<ParsedResume.Bullet> bullets = select(resume.allBullets(), bulletIds);
        List<String> ids = bullets.stream().map(ParsedResume.Bullet::id).toList();

        RewriteBatch batch = llm.structured(LlmTask.REWRITE_BULLETS, Prompts.REWRITE_BULLETS,
                prompt(jd, bullets), RewriteBatch.class, b -> b.problems(ids),
                regenerate ? LlmService.CacheMode.REFRESH : LlmService.CacheMode.USE);

        List<String> vocabulary = vocabulary(resume, jd);
        Map<String, RewriteBatch.Item> byId = batch.rewrites().stream()
                .collect(Collectors.toMap(RewriteBatch.Item::sourceBulletId, Function.identity(), (a, b) -> a));
        List<BulletRewrite> rewrites = new ArrayList<>();
        for (ParsedResume.Bullet bullet : bullets) {
            RewriteBatch.Item item = byId.get(bullet.id());
            String rewritten = item.rewritten().strip();
            List<String> javaClaims = UnsupportedClaimDetector.detect(bullet.text(), rewritten, vocabulary);
            rewrites.add(new BulletRewrite(bullet.id(), bullet.text(), rewritten,
                    clean(item.keywordsAdded()),
                    UnsupportedClaimDetector.merge(item.unsupportedClaims(), javaClaims)));
        }

        analysisService.updateInsights(userId, analysisId, i -> i.withRewrites(rewrites));
        log.info("rewrites analysis={} bullets={} flagged={}", analysisId, rewrites.size(),
                rewrites.stream().filter(BulletRewrite::hasUnsupportedClaims).count());
        return new RewritesResponse(analysisId, rewrites);
    }

    private static List<ParsedResume.Bullet> select(List<ParsedResume.Bullet> all, List<String> requested) {
        if (all.isEmpty()) throw new BadRequestException("This resume has no bullets to rewrite");
        if (requested == null || requested.isEmpty()) {
            return all.size() > MAX_BULLETS ? all.subList(0, MAX_BULLETS) : all;
        }
        Map<String, ParsedResume.Bullet> byId = new LinkedHashMap<>();
        all.forEach(b -> byId.put(b.id(), b));
        Set<String> unique = new LinkedHashSet<>(requested);
        List<String> unknown = unique.stream().filter(id -> !byId.containsKey(id)).toList();
        if (!unknown.isEmpty()) throw new BadRequestException("Unknown bullet ids: " + unknown);
        // Keep document order, whatever order the ids were sent in.
        return all.stream().filter(b -> unique.contains(b.id())).toList();
    }

    /** Terms whose sudden appearance in a rewrite is worth flagging: JD skills and the candidate's own. */
    private static List<String> vocabulary(ParsedResume resume, ParsedJd jd) {
        List<String> v = new ArrayList<>(jd.allSkills());
        v.addAll(resume.skills());
        resume.projects().forEach(p -> v.addAll(p.tech()));
        return v;
    }

    private String prompt(ParsedJd jd, List<ParsedResume.Bullet> bullets) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobDescription", jd);
        payload.put("bullets", bullets);
        try {
            return llm.truncate(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> clean(List<String> in) {
        return in == null ? List.of() : in.stream().map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
    }
}
