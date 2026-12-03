package com.resumefit.analysis;

import com.resumefit.analysis.GapAssessment.MissingSkill;
import com.resumefit.analysis.GapAssessment.WeakSkill;

import java.util.List;

/** Final, reconciled skill lists that are stored and shown. */
public record GapResult(List<String> matched, List<MissingSkill> missing, List<WeakSkill> weak) {}
