package com.resumefit.analysis;

import com.resumefit.analysis.GapAssessment.MissingSkill;
import com.resumefit.analysis.GapAssessment.Priority;
import com.resumefit.analysis.GapAssessment.WeakSkill;
import com.resumefit.jd.ParsedJd;
import com.resumefit.resume.ParsedResume;
import com.resumefit.skills.SkillNormalizer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Makes the LLM's lists consistent and double-checks them in Java. Pure logic, unit tested.
 * <ul>
 *   <li>Each skill ends up in exactly one list. On conflict: weak &gt; missing &gt; matched
 *       (when the model contradicts itself, the honest answer is the less flattering one).</li>
 *   <li>A "matched" skill that only appears in the resume's skills list, with no bullet, job title or
 *       project tech mentioning it, is moved to weak (the spec's definition of weak).</li>
 *   <li>Missing priorities are corrected from the JD: mustHave → MUST, niceToHave → NICE.</li>
 * </ul>
 */
public final class GapReconciler {

    static final String NO_EVIDENCE_REASON =
            "Listed in your skills, but no experience or project bullet shows you using it.";

    private GapReconciler() {}

    public static GapResult reconcile(GapAssessment a, ParsedResume resume, ParsedJd jd) {
        Set<String> taken = new HashSet<>();

        Map<String, WeakSkill> weak = new LinkedHashMap<>();
        for (WeakSkill w : nullSafe(a.weak())) {
            String key = SkillNormalizer.normalize(w.skill());
            if (!key.isEmpty() && taken.add(key)) {
                weak.put(key, new WeakSkill(w.skill().strip(), blankTo(w.reason(), NO_EVIDENCE_REASON)));
            }
        }

        List<MissingSkill> missing = new ArrayList<>();
        for (MissingSkill m : nullSafe(a.missing())) {
            String key = SkillNormalizer.normalize(m.skill());
            if (!key.isEmpty() && taken.add(key)) {
                missing.add(new MissingSkill(m.skill().strip(), priorityFromJd(m, jd)));
            }
        }

        String evidence = resume.evidenceText();
        List<String> matched = new ArrayList<>();
        for (String s : nullSafe(a.matched())) {
            String key = SkillNormalizer.normalize(s);
            if (key.isEmpty() || !taken.add(key)) continue;
            boolean listedInSkills = resume.skills().stream().anyMatch(r -> SkillNormalizer.sameSkill(r, s));
            if (listedInSkills && !SkillNormalizer.mentions(evidence, s)) {
                weak.put(key, new WeakSkill(s.strip(), NO_EVIDENCE_REASON));
            } else {
                matched.add(s.strip());
            }
        }

        // MUST before NICE so the most important gaps come first.
        missing.sort((x, y) -> x.priority().compareTo(y.priority()));
        return new GapResult(List.copyOf(matched), List.copyOf(missing), List.copyOf(weak.values()));
    }

    private static Priority priorityFromJd(MissingSkill m, ParsedJd jd) {
        if (jd.mustHave().stream().anyMatch(s -> SkillNormalizer.sameSkill(s, m.skill()))) return Priority.MUST;
        if (jd.niceToHave().stream().anyMatch(s -> SkillNormalizer.sameSkill(s, m.skill()))) return Priority.NICE;
        return m.priority() == null ? Priority.NICE : m.priority();
    }

    private static String blankTo(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s.strip();
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
