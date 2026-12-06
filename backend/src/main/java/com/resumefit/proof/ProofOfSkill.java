package com.resumefit.proof;

/** A small project that would give the candidate real evidence of one missing or weak skill. */
public record ProofOfSkill(String skill, String miniProject, int estimatedHours, String whatItProves) {}
