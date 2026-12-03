package com.resumefit.resume;

import java.util.List;

/** Exactly what the LLM returns for a resume. Bullets are plain strings: IDs are added in Java. */
public record ResumeExtraction(
        List<String> skills,
        List<Experience> experience,
        List<Project> projects,
        List<Education> education) {

    public record Experience(String company, String role, String period, List<String> bullets) {}

    public record Project(String name, List<String> bullets, List<String> tech) {}

    public record Education(String institution, String degree, String year) {}
}
