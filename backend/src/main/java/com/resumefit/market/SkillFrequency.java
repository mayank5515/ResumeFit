package com.resumefit.market;

/**
 * One skill across the selected JDs: in how many it appears, how often as a must-have, and
 * whether the resume covers it. Stored as a list in market_reports.skill_frequency_json.
 */
public record SkillFrequency(String skill, int count, double frequency, int mustHaveCount, boolean covered) {}
