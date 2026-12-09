package com.resumefit.analysis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.analysis.AnalysisDtos.AnalysisDetail;
import com.resumefit.analysis.AnalysisDtos.AnalysisSummary;
import com.resumefit.analysis.AnalysisDtos.CreateAnalysisRequest;
import com.resumefit.analysis.AnalysisDtos.Insights;
import com.resumefit.analysis.AnalysisDtos.JdRef;
import com.resumefit.analysis.AnalysisDtos.ResumeRef;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.jd.JdService;
import com.resumefit.jd.JobDescription;
import com.resumefit.jd.ParsedJd;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
import com.resumefit.llm.Prompts;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final AnalysisRepository analyses;
    private final ResumeService resumeService;
    private final JdService jdService;
    private final LlmService llm;
    private final ScoringService scoring;
    private final ObjectMapper objectMapper;

    public AnalysisDetail create(Long userId, CreateAnalysisRequest req) {
        Resume resume = resumeService.find(userId, req.resumeId());
        JobDescription jd = req.jdId() != null ? jdService.find(userId, req.jdId()) : jdService.create(userId, req.jd());
        ParsedResume parsedResume = resumeService.parsed(resume);
        ParsedJd parsedJd = jdService.parsed(jd);

        // 1) Semantic similarity of the full texts (cheap, deterministic).
        double cosine = CosineSimilarity.of(resumeService.embedding(resume), jdService.embedding(jd));
        BigDecimal embeddingScore = scoring.embeddingScore(cosine);

        // 2) LLM rubric over the structured versions of both documents.
        GapAssessment assessment = llm.structured(LlmTask.GAP_ANALYSIS, Prompts.GAP_ANALYSIS,
                gapPrompt(parsedResume, parsedJd), GapAssessment.class, GapAssessment::problems);
        BigDecimal llmScore = ScoringService.clampScore(assessment.llmScore());

        // 3) Java reconciliation + hybrid score.
        GapResult gap = GapReconciler.reconcile(assessment, parsedResume, parsedJd);
        BigDecimal score = scoring.finalScore(embeddingScore, llmScore);

        Analysis a = new Analysis();
        a.setUserId(userId);
        a.setResumeId(resume.getId());
        a.setJdId(jd.getId());
        a.setScore(score);
        a.setEmbeddingScore(embeddingScore);
        a.setLlmScore(llmScore);
        a.setMatchedJson(objectMapper.valueToTree(gap.matched()));
        a.setMissingJson(objectMapper.valueToTree(gap.missing()));
        a.setWeakJson(objectMapper.valueToTree(gap.weak()));
        a.setSuggestionsJson(objectMapper.valueToTree(new Insights(assessment.summary(), assessment.rubric(), null, null)));
        a = analyses.save(a);
        log.info("analysis id={} user={} cosine={} embeddingScore={} llmScore={} score={}", a.getId(), userId,
                String.format("%.4f", cosine), embeddingScore, llmScore, score);
        return toDetail(a, resume, jd, parsedJd);
    }

    @Transactional(readOnly = true)
    public List<AnalysisSummary> list(Long userId) {
        return analyses.findSummaries(userId);
    }

    @Transactional(readOnly = true)
    public AnalysisDetail get(Long userId, Long id) {
        Analysis a = find(userId, id);
        Resume resume = resumeService.find(userId, a.getResumeId());
        JobDescription jd = jdService.find(userId, a.getJdId());
        return toDetail(a, resume, jd, jdService.parsed(jd));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        analyses.delete(find(userId, id));
    }

    public Analysis find(Long userId, Long id) {
        return analyses.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Analysis", id));
    }

    /** The stored insights (summary, rubric, rewrites, proof); never null. */
    public Insights insights(Analysis a) {
        Insights i = read(a.getSuggestionsJson(), new TypeReference<>() {});
        return i != null ? i : new Insights(null, null, null, null);
    }

    /** Applies a change to the stored insights of the user's analysis and saves it. */
    @Transactional
    public Insights updateInsights(Long userId, Long analysisId, java.util.function.UnaryOperator<Insights> change) {
        Analysis a = find(userId, analysisId);
        Insights updated = change.apply(insights(a));
        a.setSuggestionsJson(objectMapper.valueToTree(updated));
        analyses.save(a);
        return updated;
    }

    /** Matched / missing / weak lists as stored, for features that build on an analysis. */
    public GapResult gap(Analysis a) {
        return new GapResult(
                read(a.getMatchedJson(), new TypeReference<>() {}),
                read(a.getMissingJson(), new TypeReference<>() {}),
                read(a.getWeakJson(), new TypeReference<>() {}));
    }

    private String gapPrompt(ParsedResume resume, ParsedJd jd) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobDescription", jd);
        payload.put("resume", resume);
        try {
            return llm.truncate(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private AnalysisDetail toDetail(Analysis a, Resume resume, JobDescription jd, ParsedJd parsedJd) {
        Insights insights = insights(a);
        return new AnalysisDetail(
                a.getId(),
                new ResumeRef(resume.getId(), resume.getFileName()),
                new JdRef(jd.getId(), jd.getCompany(), jd.getRole(), parsedJd.seniority()),
                a.getScore(), a.getEmbeddingScore(), a.getLlmScore(),
                insights == null ? null : insights.rubric(),
                read(a.getMatchedJson(), new TypeReference<>() {}),
                read(a.getMissingJson(), new TypeReference<>() {}),
                read(a.getWeakJson(), new TypeReference<>() {}),
                insights == null ? null : insights.summary(),
                insights == null ? null : insights.rewrites(),
                insights == null ? null : insights.proofOfSkill(),
                a.getCreatedAt());
    }

    private <T> T read(JsonNode node, TypeReference<T> type) {
        if (node == null || node.isNull()) return null;
        try {
            return objectMapper.readerFor(type).readValue(node);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Unreadable stored analysis JSON", e);
        }
    }
}
