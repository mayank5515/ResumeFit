package com.resumefit.resume;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The stored shape of a parsed resume (resumes.parsed_json). Every bullet has a stable ID assigned
 * in Java ({@code exp0-b1}, {@code proj2-b0}), so later features (rewrites, versions) can refer to
 * bullets without trusting the LLM to invent or keep IDs.
 * <p>
 * {@code contact} and {@code summary} were added later: resumes parsed before that have them as
 * {@code null}, and {@link #hasHeader()} is false until the header is extracted on demand.
 */
public record ParsedResume(
        List<String> skills,
        List<Experience> experience,
        List<Project> projects,
        List<Education> education,
        Contact contact,
        String summary) {

    public ParsedResume(List<String> skills, List<Experience> experience, List<Project> projects,
                        List<Education> education) {
        this(skills, experience, projects, education, null, null);
    }

    /** Same content, with the header replaced. */
    public ParsedResume withHeader(Contact newContact, String newSummary) {
        return new ParsedResume(skills, experience, projects, education,
                newContact == null ? Contact.EMPTY : newContact, newSummary == null ? "" : newSummary.strip());
    }

    /** Whether contact/summary have been extracted (they may still be empty if the resume has none). */
    @JsonIgnore
    public boolean hasHeader() {
        return contact != null;
    }

    public record Bullet(String id, String text) {}

    public record Experience(String company, String role, String period, List<Bullet> bullets) {}

    public record Project(String name, List<Bullet> bullets, List<String> tech) {}

    public record Education(String institution, String degree, String year) {}

    public static ParsedResume from(ResumeExtraction x) {
        List<String> skills = cleanList(x.skills());

        List<Experience> experience = new ArrayList<>();
        List<ResumeExtraction.Experience> exps = nullSafe(x.experience());
        for (int i = 0; i < exps.size(); i++) {
            ResumeExtraction.Experience e = exps.get(i);
            experience.add(new Experience(str(e.company()), str(e.role()), str(e.period()),
                    bullets("exp" + i, e.bullets())));
        }

        List<Project> projects = new ArrayList<>();
        List<ResumeExtraction.Project> projs = nullSafe(x.projects());
        for (int i = 0; i < projs.size(); i++) {
            ResumeExtraction.Project p = projs.get(i);
            projects.add(new Project(str(p.name()), bullets("proj" + i, p.bullets()), cleanList(p.tech())));
        }

        List<Education> education = nullSafe(x.education()).stream()
                .map(e -> new Education(str(e.institution()), str(e.degree()), str(e.year())))
                .toList();

        return new ParsedResume(skills, List.copyOf(experience), List.copyOf(projects), education,
                x.contact() == null ? Contact.EMPTY : x.contact(), str(x.summary()));
    }

    /** All bullets in document order. */
    @JsonIgnore
    public List<Bullet> allBullets() {
        return Stream.concat(
                experience.stream().flatMap(e -> e.bullets().stream()),
                projects.stream().flatMap(p -> p.bullets().stream())).toList();
    }

    /** Text that counts as evidence of a skill: bullets, job titles and project tech lists. */
    public String evidenceText() {
        StringBuilder sb = new StringBuilder();
        experience.forEach(e -> {
            sb.append(e.role()).append('\n');
            e.bullets().forEach(b -> sb.append(b.text()).append('\n'));
        });
        projects.forEach(p -> {
            sb.append(p.name()).append('\n').append(String.join(", ", p.tech())).append('\n');
            p.bullets().forEach(b -> sb.append(b.text()).append('\n'));
        });
        return sb.toString();
    }

    @JsonIgnore
    public boolean isEmpty() {
        return skills.isEmpty() && experience.isEmpty() && projects.isEmpty();
    }

    private static List<Bullet> bullets(String prefix, List<String> texts) {
        List<String> clean = cleanList(texts);
        List<Bullet> out = new ArrayList<>(clean.size());
        for (int j = 0; j < clean.size(); j++) {
            out.add(new Bullet(prefix + "-b" + j, clean.get(j)));
        }
        return List.copyOf(out);
    }

    private static List<String> cleanList(List<String> in) {
        return nullSafe(in).stream().map(ParsedResume::str).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String str(String s) {
        return s == null ? "" : s.strip();
    }
}
