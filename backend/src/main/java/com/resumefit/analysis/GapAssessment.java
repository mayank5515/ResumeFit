package com.resumefit.analysis;

import java.util.ArrayList;
import java.util.List;

/** What the LLM returns for a gap analysis. */
public record GapAssessment(
        int llmScore,
        Rubric rubric,
        List<String> matched,
        List<MissingSkill> missing,
        List<WeakSkill> weak,
        String summary) {

    public enum Priority { MUST, NICE }

    public record Rubric(int mustHaveCoverage, int evidenceStrength, int seniorityFit, int responsibilitiesFit) {}

    public record MissingSkill(String skill, Priority priority) {}

    public record WeakSkill(String skill, String reason) {}

    /** Semantic checks the JSON schema can't express. Messages go back to the model on the retry. */
    public List<String> problems() {
        List<String> p = new ArrayList<>();
        checkRange(p, "llmScore", llmScore);
        if (rubric != null) {
            checkRange(p, "rubric.mustHaveCoverage", rubric.mustHaveCoverage());
            checkRange(p, "rubric.evidenceStrength", rubric.evidenceStrength());
            checkRange(p, "rubric.seniorityFit", rubric.seniorityFit());
            checkRange(p, "rubric.responsibilitiesFit", rubric.responsibilitiesFit());
        }
        return p;
    }

    private static void checkRange(List<String> problems, String field, int value) {
        if (value < 0 || value > 100) problems.add(field + " must be between 0 and 100 (was " + value + ")");
    }
}
