package com.resumefit.proof;

import com.resumefit.skills.SkillNormalizer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What the LLM returns for proof-of-skill. */
public record ProofBatch(List<ProofOfSkill> items) {

    public static final int MAX_HOURS = 80;

    /** One item per requested skill, sensible hours, no empty text. Messages go back to the model. */
    public List<String> problems(List<String> requestedSkills) {
        List<String> p = new ArrayList<>();
        Set<String> requested = new HashSet<>(SkillNormalizer.normalizeAll(requestedSkills));
        Set<String> seen = new HashSet<>();
        for (ProofOfSkill item : items == null ? List.<ProofOfSkill>of() : items) {
            String key = SkillNormalizer.normalize(item.skill());
            if (!requested.contains(key)) {
                p.add("skill \"" + item.skill() + "\" was not requested; use the skill names exactly as given");
            } else if (!seen.add(key)) {
                p.add("skill \"" + item.skill() + "\" appears more than once");
            }
            if (item.estimatedHours() < 1 || item.estimatedHours() > MAX_HOURS) {
                p.add("estimatedHours for \"" + item.skill() + "\" must be between 1 and " + MAX_HOURS
                        + " (was " + item.estimatedHours() + ")");
            }
            if (blank(item.miniProject()) || blank(item.whatItProves())) {
                p.add("miniProject and whatItProves must not be empty for \"" + item.skill() + "\"");
            }
        }
        Set<String> missing = new LinkedHashSet<>();
        for (String s : requestedSkills) {
            if (!seen.contains(SkillNormalizer.normalize(s))) missing.add(s);
        }
        if (!missing.isEmpty()) p.add("missing items for skills " + missing + "; return one item per skill");
        return p;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
