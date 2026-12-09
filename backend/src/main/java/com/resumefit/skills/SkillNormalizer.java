package com.resumefit.skills;

import java.text.Normalizer;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns skill names into one canonical form so "SpringBoot", "spring-boot" and "Spring Boot" are the
 * same skill. Pure Java (no Spring), used by gap analysis now and the market view in Phase 4.
 */
public final class SkillNormalizer {

    /** Canonical names for common variants. Keys are already in "squashed" form (see {@link #squash}). */
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("springboot", "spring boot"),
            Map.entry("springframework", "spring"),
            Map.entry("js", "javascript"),
            Map.entry("ecmascript", "javascript"),
            Map.entry("ts", "typescript"),
            Map.entry("reactjs", "react"),
            Map.entry("react.js", "react"),
            Map.entry("nodejs", "node.js"),
            Map.entry("node", "node.js"),
            Map.entry("nextjs", "next.js"),
            Map.entry("vuejs", "vue"),
            Map.entry("angularjs", "angular"),
            Map.entry("postgres", "postgresql"),
            Map.entry("psql", "postgresql"),
            Map.entry("mongo", "mongodb"),
            Map.entry("k8s", "kubernetes"),
            Map.entry("golang", "go"),
            Map.entry("py", "python"),
            Map.entry("dotnet", ".net"),
            Map.entry("csharp", "c#"),
            Map.entry("cpp", "c++"),
            Map.entry("aws", "aws"),
            Map.entry("amazonwebservices", "aws"),
            Map.entry("gcp", "google cloud"),
            Map.entry("googlecloudplatform", "google cloud"),
            Map.entry("msazure", "azure"),
            Map.entry("microsoftazure", "azure"),
            Map.entry("restapi", "rest apis"),
            Map.entry("restapis", "rest apis"),
            Map.entry("restful", "rest apis"),
            Map.entry("restfulapis", "rest apis"),
            Map.entry("restfulservices", "rest apis"),
            Map.entry("cicd", "ci/cd"),
            Map.entry("ml", "machine learning"),
            Map.entry("ai", "artificial intelligence"),
            Map.entry("tailwind", "tailwind css"),
            Map.entry("tailwindcss", "tailwind css"),
            Map.entry("githubactions", "github actions"),
            Map.entry("apachekafka", "kafka"),
            Map.entry("dockercompose", "docker compose"),
            Map.entry("sqlserver", "sql server"),
            Map.entry("mssql", "sql server"));

    /**
     * Knowing the key implies knowing each value: PostgreSQL experience covers a "SQL" requirement,
     * Spring Boot covers "Spring". Deliberately small and conservative: only clear-cut cases.
     */
    private static final Map<String, Set<String>> IMPLIES = Map.ofEntries(
            Map.entry("postgresql", Set.of("sql")),
            Map.entry("mysql", Set.of("sql")),
            Map.entry("sql server", Set.of("sql")),
            Map.entry("oracle", Set.of("sql")),
            Map.entry("mariadb", Set.of("sql")),
            Map.entry("sqlite", Set.of("sql")),
            Map.entry("spring boot", Set.of("spring")),
            Map.entry("typescript", Set.of("javascript")),
            Map.entry("next.js", Set.of("react")),
            Map.entry("github actions", Set.of("ci/cd")),
            Map.entry("jenkins", Set.of("ci/cd")),
            Map.entry("gitlab ci", Set.of("ci/cd")));

    private static final Pattern SPACES = Pattern.compile("\\s+");
    /** Keeps characters that are meaningful in tech names: c++, c#, .net, node.js, ci/cd. */
    private static final Pattern NOISE = Pattern.compile("[^a-z0-9+#./ ]");

    private SkillNormalizer() {}

    /** Canonical lower-case name, e.g. "  Spring-Boot " → "spring boot", "JS" → "javascript". */
    public static String normalize(String skill) {
        if (skill == null) return "";
        String s = Normalizer.normalize(skill, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
        s = s.replace('-', ' ').replace('_', ' ');
        s = NOISE.matcher(s).replaceAll(" ");
        s = SPACES.matcher(s).replaceAll(" ").trim();
        s = trimDots(s);
        String alias = ALIASES.get(squash(s));
        return alias != null ? alias : s;
    }

    /** Normalized, de-duplicated, order-preserving; blanks dropped. */
    public static List<String> normalizeAll(Collection<String> skills) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : skills) {
            String n = normalize(s);
            if (!n.isEmpty()) out.add(n);
        }
        return List.copyOf(out);
    }

    public static boolean sameSkill(String a, String b) {
        String na = normalize(a);
        return !na.isEmpty() && na.equals(normalize(b));
    }

    /**
     * Whether free text (a resume bullet, a tech list) mentions the skill. Matches whole words of the
     * canonical name, and also the "squashed" form so "springboot" in text matches "spring boot".
     */
    public static boolean mentions(String text, String skill) {
        String canonical = normalize(skill);
        if (canonical.isEmpty() || text == null || text.isBlank()) return false;
        String haystack = " " + normalizeText(text) + " ";
        if (haystack.contains(" " + canonical + " ")) return true;
        String squashedHaystack = squash(haystack);
        String squashedSkill = squash(canonical);
        // Squashed matching only for names long enough not to match by accident ("go" inside "google").
        if (squashedSkill.length() >= 5 && squashedHaystack.contains(squashedSkill)) return true;
        // An alias in the text ("k8s", "postgres") counts as a mention of the canonical skill.
        for (String token : haystack.trim().split(" ")) {
            if (canonical.equals(ALIASES.get(squash(token)))) return true;
        }
        return false;
    }

    /** Canonical skills plus everything they imply, e.g. [postgresql] → [postgresql, sql]. */
    public static Set<String> withImplied(Collection<String> skills) {
        Set<String> out = new LinkedHashSet<>(normalizeAll(skills));
        for (String s : List.copyOf(out)) out.addAll(IMPLIES.getOrDefault(s, Set.of()));
        return out;
    }

    /** Text normalized the same way as skill names, but keeping every word. */
    static String normalizeText(String text) {
        String s = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        s = s.replace('-', ' ').replace('_', ' ').replace(',', ' ').replace(';', ' ')
                .replace('(', ' ').replace(')', ' ');
        s = NOISE.matcher(s).replaceAll(" ");
        StringBuilder out = new StringBuilder();
        for (String token : SPACES.split(s.trim())) {
            String t = trimDots(token);
            if (!t.isEmpty()) out.append(t).append(' ');
        }
        return out.toString().trim();
    }

    private static String squash(String s) {
        return s.replace(" ", "");
    }

    /** "java." at the end of a sentence → "java", but ".net" and "node.js" stay intact. */
    private static String trimDots(String s) {
        String t = s;
        while (t.endsWith(".")) t = t.substring(0, t.length() - 1);
        return t;
    }
}
