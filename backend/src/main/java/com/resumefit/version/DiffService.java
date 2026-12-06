package com.resumefit.version;

import com.resumefit.resume.ParsedResume;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Compares two resume contents. Bullets are matched by their stable id (versions only ever change
 * bullet text), which gives exact "this bullet changed from X to Y" answers instead of a fuzzy text
 * diff. Also renders both sides as plain text for the side-by-side viewer. Pure, unit tested.
 */
public final class DiffService {

    private DiffService() {}

    public enum ChangeType { SAME, CHANGED, ADDED, REMOVED }

    public record BulletChange(String bulletId, String section, ChangeType type, String before, String after) {}

    public record Stats(int changed, int added, int removed, int unchanged) {}

    public record Result(String leftText, String rightText, List<BulletChange> changes, Stats stats) {}

    public static Result diff(ParsedResume left, ParsedResume right) {
        Map<String, Located> l = index(left);
        Map<String, Located> r = index(right);

        List<BulletChange> changes = new ArrayList<>();
        for (var e : l.entrySet()) {
            Located before = e.getValue();
            Located after = r.get(e.getKey());
            if (after == null) {
                changes.add(new BulletChange(e.getKey(), before.section(), ChangeType.REMOVED, before.text(), null));
            } else {
                ChangeType t = Objects.equals(before.text(), after.text()) ? ChangeType.SAME : ChangeType.CHANGED;
                changes.add(new BulletChange(e.getKey(), before.section(), t, before.text(), after.text()));
            }
        }
        for (var e : r.entrySet()) {
            if (!l.containsKey(e.getKey())) {
                changes.add(new BulletChange(e.getKey(), e.getValue().section(), ChangeType.ADDED, null, e.getValue().text()));
            }
        }

        Stats stats = new Stats(count(changes, ChangeType.CHANGED), count(changes, ChangeType.ADDED),
                count(changes, ChangeType.REMOVED), count(changes, ChangeType.SAME));
        return new Result(render(left), render(right), List.copyOf(changes), stats);
    }

    /** Readable plain-text form of a resume, one line per item, stable across versions. */
    public static String render(ParsedResume p) {
        StringBuilder sb = new StringBuilder();
        if (p.summary() != null && !p.summary().isBlank()) {
            sb.append("SUMMARY\n").append(p.summary().strip()).append("\n\n");
        }
        if (!p.skills().isEmpty()) {
            sb.append("SKILLS\n").append(String.join(", ", p.skills())).append("\n\n");
        }
        if (!p.experience().isEmpty()) {
            sb.append("EXPERIENCE\n");
            for (var e : p.experience()) {
                sb.append(join(" · ", e.role(), e.company()));
                if (!e.period().isBlank()) sb.append(" (").append(e.period()).append(')');
                sb.append('\n');
                e.bullets().forEach(b -> sb.append("• ").append(b.text()).append('\n'));
                sb.append('\n');
            }
        }
        if (!p.projects().isEmpty()) {
            sb.append("PROJECTS\n");
            for (var pr : p.projects()) {
                sb.append(pr.name());
                if (!pr.tech().isEmpty()) sb.append(" (").append(String.join(", ", pr.tech())).append(')');
                sb.append('\n');
                pr.bullets().forEach(b -> sb.append("• ").append(b.text()).append('\n'));
                sb.append('\n');
            }
        }
        if (!p.education().isEmpty()) {
            sb.append("EDUCATION\n");
            p.education().forEach(ed -> sb.append(join(" · ", ed.degree(), ed.institution(), ed.year())).append('\n'));
        }
        return sb.toString().strip() + "\n";
    }

    private record Located(String section, String text) {}

    private static Map<String, Located> index(ParsedResume p) {
        Map<String, Located> out = new LinkedHashMap<>();
        p.experience().forEach(e -> e.bullets().forEach(b ->
                out.put(b.id(), new Located(join(" · ", e.role(), e.company()), b.text()))));
        p.projects().forEach(pr -> pr.bullets().forEach(b -> out.put(b.id(), new Located(pr.name(), b.text()))));
        return out;
    }

    private static String join(String sep, String... parts) {
        List<String> nonBlank = new ArrayList<>();
        for (String s : parts) if (s != null && !s.isBlank()) nonBlank.add(s.strip());
        return String.join(sep, nonBlank);
    }

    private static int count(List<BulletChange> changes, ChangeType type) {
        return (int) changes.stream().filter(c -> c.type() == type).count();
    }
}
