package com.resumefit.proof;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.analysis.Analysis;
import com.resumefit.analysis.AnalysisService;
import com.resumefit.analysis.GapAssessment;
import com.resumefit.analysis.GapResult;
import com.resumefit.jd.JdService;
import com.resumefit.jd.ParsedJd;
import com.resumefit.llm.LlmService;
import com.resumefit.llm.LlmTask;
import com.resumefit.llm.Prompts;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.ResumeService;
import com.resumefit.skills.SkillNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProofService {

    /** Most important gaps only: MUST-missing first, then NICE-missing, then weak. */
    public static final int MAX_SKILLS = 8;

    private final AnalysisService analysisService;
    private final ResumeService resumeService;
    private final JdService jdService;
    private final LlmService llm;
    private final ObjectMapper objectMapper;

    public record ProofResponse(Long analysisId, List<ProofOfSkill> items) {}

    public ProofResponse generate(Long userId, Long analysisId) {
        return generate(userId, analysisId, false);
    }

    /** @param regenerate skip the cached answer and ask the model again */
    public ProofResponse generate(Long userId, Long analysisId, boolean regenerate) {
        Analysis analysis = analysisService.find(userId, analysisId);
        List<String> skills = skillsToProve(analysisService.gap(analysis));
        List<ProofOfSkill> items;
        if (skills.isEmpty()) {
            items = List.of(); // nothing missing or weak: no AI call needed
        } else {
            ParsedResume resume = resumeService.parsed(resumeService.find(userId, analysis.getResumeId()));
            ParsedJd jd = jdService.parsed(jdService.find(userId, analysis.getJdId()));
            ProofBatch batch = llm.structured(LlmTask.PROOF_OF_SKILL, Prompts.PROOF_OF_SKILL,
                    prompt(jd, resume, skills), ProofBatch.class, b -> b.problems(skills),
                    regenerate ? LlmService.CacheMode.REFRESH : LlmService.CacheMode.USE);
            items = inRequestedOrder(batch, skills);
        }
        analysisService.updateInsights(userId, analysisId, i -> i.withProofOfSkill(items));
        log.info("proof-of-skill analysis={} skills={}", analysisId, items.size());
        return new ProofResponse(analysisId, items);
    }

    static List<String> skillsToProve(GapResult gap) {
        List<String> out = new ArrayList<>();
        gap.missing().stream().filter(m -> m.priority() == GapAssessment.Priority.MUST).forEach(m -> out.add(m.skill()));
        gap.missing().stream().filter(m -> m.priority() != GapAssessment.Priority.MUST).forEach(m -> out.add(m.skill()));
        gap.weak().forEach(w -> out.add(w.skill()));
        return out.size() > MAX_SKILLS ? List.copyOf(out.subList(0, MAX_SKILLS)) : List.copyOf(out);
    }

    /** Uses our skill spelling and order, whatever the model returned. */
    private static List<ProofOfSkill> inRequestedOrder(ProofBatch batch, List<String> skills) {
        Map<String, ProofOfSkill> byKey = new LinkedHashMap<>();
        batch.items().forEach(i -> byKey.putIfAbsent(SkillNormalizer.normalize(i.skill()), i));
        return skills.stream().map(s -> {
            ProofOfSkill i = byKey.get(SkillNormalizer.normalize(s));
            return new ProofOfSkill(s, i.miniProject().strip(), i.estimatedHours(), i.whatItProves().strip());
        }).toList();
    }

    private String prompt(ParsedJd jd, ParsedResume resume, List<String> skills) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("targetRole", jd.role());
        payload.put("seniority", jd.seniority());
        payload.put("candidateSkills", resume.skills());
        payload.put("skillsToCover", skills);
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
