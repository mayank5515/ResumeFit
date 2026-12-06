package com.resumefit.version;

import com.resumefit.resume.ParsedResume;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Builds a version's content: the base resume with accepted rewrites swapped in by bullet id. Pure. */
public final class VersionContent {

    private VersionContent() {}

    public record Replacement(String bulletId, String text) {}

    public static ParsedResume apply(ParsedResume base, List<Replacement> replacements) {
        Map<String, String> byId = new HashMap<>();
        for (Replacement r : replacements) {
            if (byId.put(r.bulletId(), r.text().strip()) != null) {
                throw new IllegalArgumentException("Bullet " + r.bulletId() + " was given more than once");
            }
        }
        Set<String> known = new HashSet<>();
        base.allBullets().forEach(b -> known.add(b.id()));
        List<String> unknown = byId.keySet().stream().filter(id -> !known.contains(id)).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Unknown bullet ids: " + unknown);
        }

        List<ParsedResume.Experience> experience = base.experience().stream()
                .map(e -> new ParsedResume.Experience(e.company(), e.role(), e.period(), replace(e.bullets(), byId)))
                .toList();
        List<ParsedResume.Project> projects = base.projects().stream()
                .map(p -> new ParsedResume.Project(p.name(), replace(p.bullets(), byId), p.tech()))
                .toList();
        return new ParsedResume(base.skills(), experience, projects, base.education(), base.contact(), base.summary());
    }

    private static List<ParsedResume.Bullet> replace(List<ParsedResume.Bullet> bullets, Map<String, String> byId) {
        return bullets.stream()
                .map(b -> byId.containsKey(b.id()) ? new ParsedResume.Bullet(b.id(), byId.get(b.id())) : b)
                .toList();
    }
}
