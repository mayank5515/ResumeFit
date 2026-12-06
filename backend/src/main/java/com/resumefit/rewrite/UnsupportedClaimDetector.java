package com.resumefit.rewrite;

import com.resumefit.skills.SkillNormalizer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Java's own hallucination check on a rewritten bullet, independent of what the model admits to.
 * Flags anything in the rewrite that the original bullet doesn't contain:
 * <ul>
 *   <li><b>numbers</b>: "40%", "3x", "$2M", "10k", "5+" (the spec forbids invented metrics), and</li>
 *   <li><b>known tools/skills</b>: any term from the vocabulary (JD skills + the candidate's own skills)
 *       that the rewrite mentions and the original doesn't.</li>
 * </ul>
 * Pure, deterministic, unit tested.
 */
public final class UnsupportedClaimDetector {

    private static final Pattern NUMBER_TOKEN =
            Pattern.compile("^[$€£₹]?\\d[\\d.,]*(%|x|k|m|b|\\+)?$", Pattern.CASE_INSENSITIVE);
    private static final String STRIP = "\"'“”‘’()[]{},;:!?";

    private UnsupportedClaimDetector() {}

    public static List<String> detect(String original, String rewritten, Collection<String> vocabulary) {
        List<String> claims = new ArrayList<>();
        if (rewritten == null || rewritten.isBlank()) return claims;
        String orig = original == null ? "" : original;

        Set<String> originalNumbers = numberCores(orig).keySet();
        numberCores(rewritten).forEach((core, display) -> {
            if (!originalNumbers.contains(core)) {
                claims.add("Number \"" + display + "\" isn't in the original bullet");
            }
        });

        Set<String> seenTerms = new HashSet<>();
        for (String term : vocabulary) {
            String key = SkillNormalizer.normalize(term);
            if (key.isEmpty() || !seenTerms.add(key)) continue;
            if (SkillNormalizer.mentions(rewritten, term) && !SkillNormalizer.mentions(orig, term)) {
                claims.add("\"" + term.strip() + "\" isn't mentioned in the original bullet");
            }
        }
        return claims;
    }

    /** Model-reported claims first, then Java's, without duplicates (compared case-insensitively). */
    public static List<String> merge(List<String> fromModel, List<String> fromJava) {
        Map<String, String> out = new LinkedHashMap<>();
        for (List<String> list : List.of(fromModel == null ? List.<String>of() : fromModel, fromJava)) {
            for (String c : list) {
                if (c != null && !c.isBlank()) out.putIfAbsent(c.strip().toLowerCase(Locale.ROOT), c.strip());
            }
        }
        return List.copyOf(out.values());
    }

    /** Numeric "core" (digits and decimal point) → how it appeared, e.g. "40" → "40%". */
    static Map<String, String> numberCores(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String raw : text.split("\\s+")) {
            String token = strip(raw);
            if (token.isEmpty() || !NUMBER_TOKEN.matcher(token).matches()) continue;
            String core = token.replaceAll("[^\\d.]", "");
            if (core.endsWith(".")) core = core.substring(0, core.length() - 1);
            if (!core.isEmpty()) out.putIfAbsent(core, token);
        }
        return out;
    }

    private static String strip(String s) {
        int start = 0, end = s.length();
        while (start < end && STRIP.indexOf(s.charAt(start)) >= 0) start++;
        // Trailing sentence punctuation too: "(2023)." -> "2023"
        while (end > start && (STRIP.indexOf(s.charAt(end - 1)) >= 0 || s.charAt(end - 1) == '.')) end--;
        return s.substring(start, end);
    }
}
