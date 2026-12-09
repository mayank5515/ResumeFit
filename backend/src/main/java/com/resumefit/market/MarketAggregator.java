package com.resumefit.market;

import com.resumefit.jd.ParsedJd;
import com.resumefit.resume.ParsedResume;
import com.resumefit.skills.SkillNormalizer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure aggregation behind the market view (no AI call): normalizes every JD's skills
 * ("SpringBoot" → "spring boot", "k8s" → "kubernetes"), counts in how many JDs each appears,
 * and checks the resume against each one.
 */
public final class MarketAggregator {

    private MarketAggregator() {}

    public static List<SkillFrequency> aggregate(List<ParsedJd> jds, ParsedResume resume) {
        Map<String, int[]> counts = new LinkedHashMap<>(); // skill -> {count, mustHaveCount}
        for (ParsedJd jd : jds) {
            Map<String, Boolean> inThisJd = new LinkedHashMap<>(); // skill -> must-have here?
            jd.mustHave().forEach(s -> put(inThisJd, s, true));
            jd.niceToHave().forEach(s -> put(inThisJd, s, false));
            inThisJd.forEach((skill, must) -> {
                int[] c = counts.computeIfAbsent(skill, k -> new int[2]);
                c[0]++;
                if (must) c[1]++;
            });
        }

        List<String> declared = new ArrayList<>(resume.skills());
        resume.projects().forEach(p -> declared.addAll(p.tech()));
        // "PostgreSQL" on the resume covers a "SQL" requirement, "Spring Boot" covers "Spring", etc.
        Set<String> resumeSkills = SkillNormalizer.withImplied(declared);
        String evidence = resume.evidenceText();
        int total = jds.size();

        return counts.entrySet().stream()
                .map(e -> new SkillFrequency(
                        e.getKey(),
                        e.getValue()[0],
                        percent(e.getValue()[0], total),
                        e.getValue()[1],
                        resumeSkills.contains(e.getKey()) || SkillNormalizer.mentions(evidence, e.getKey())))
                .sorted(Comparator.comparingInt(SkillFrequency::count).reversed()
                        .thenComparing(Comparator.comparingInt(SkillFrequency::mustHaveCount).reversed())
                        .thenComparing(SkillFrequency::skill))
                .toList();
    }

    /** A must-have mention wins over a nice-to-have one within the same JD. */
    private static void put(Map<String, Boolean> map, String rawSkill, boolean must) {
        String skill = SkillNormalizer.normalize(rawSkill);
        if (skill.isEmpty()) return;
        map.merge(skill, must, Boolean::logicalOr);
    }

    static double percent(int count, int total) {
        if (total == 0) return 0;
        return BigDecimal.valueOf(count * 100.0 / total).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
