package com.resumefit.jd;

import com.resumefit.skills.SkillNormalizer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the LLM returns for a job description, also the stored shape (job_descriptions.parsed_json). */
public record ParsedJd(
        String role,
        Seniority seniority,
        List<String> mustHave,
        List<String> niceToHave,
        List<String> responsibilities) {

    public enum Seniority { INTERN, JUNIOR, MID, SENIOR, LEAD, PRINCIPAL, UNSPECIFIED }

    /** De-duplicates skills (by normalized name) and removes nice-to-haves that are already must-haves. */
    public ParsedJd cleaned() {
        List<String> must = dedupe(mustHave, Set.of());
        Set<String> mustNormalized = new HashSet<>(SkillNormalizer.normalizeAll(must));
        List<String> nice = dedupe(niceToHave, mustNormalized);
        List<String> resp = responsibilities == null ? List.of()
                : responsibilities.stream().map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
        return new ParsedJd(role == null ? "" : role.strip(), seniority == null ? Seniority.UNSPECIFIED : seniority,
                must, nice, resp);
    }

    public List<String> allSkills() {
        return java.util.stream.Stream.concat(mustHave.stream(), niceToHave.stream()).toList();
    }

    private static List<String> dedupe(List<String> skills, Set<String> exclude) {
        if (skills == null) return List.of();
        Set<String> seen = new HashSet<>(exclude);
        return skills.stream()
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .filter(s -> seen.add(SkillNormalizer.normalize(s)))
                .toList();
    }
}
