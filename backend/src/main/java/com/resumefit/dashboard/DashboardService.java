package com.resumefit.dashboard;

import com.resumefit.analysis.AnalysisDtos.AnalysisSummary;
import com.resumefit.analysis.AnalysisRepository;
import com.resumefit.jd.JobDescriptionRepository;
import com.resumefit.market.MarketDtos.MarketReportSummary;
import com.resumefit.market.MarketReportRepository;
import com.resumefit.market.MarketService;
import com.resumefit.ratelimit.AiRateLimiter;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.version.ResumeVersionRepository;
import com.resumefit.version.VersionDtos.VersionSummary;
import com.resumefit.version.VersionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Everything the dashboard shows, in one request. */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AnalysisRepository analyses;
    private final ResumeRepository resumes;
    private final JobDescriptionRepository jds;
    private final ResumeVersionRepository versions;
    private final MarketReportRepository reports;
    private final VersionService versionService;
    private final MarketService marketService;
    private final AiRateLimiter limiter;

    public record Counts(long resumes, long jobDescriptions, long analyses, long versions, long marketReports,
                         BigDecimal averageScore) {}

    public record Dashboard(Counts counts, List<AnalysisSummary> recentAnalyses, List<VersionSummary> recentVersions,
                            List<MarketReportSummary> recentMarketReports, AiRateLimiter.Quota aiQuota) {}

    @Transactional(readOnly = true)
    public Dashboard get(Long userId) {
        Double avg = analyses.averageScore(userId);
        Counts counts = new Counts(resumes.countByUserId(userId), jds.countByUserId(userId),
                analyses.countByUserId(userId), versions.countByUserId(userId), reports.countByUserId(userId),
                avg == null ? null : BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
        return new Dashboard(counts,
                analyses.findSummaries(userId).stream().limit(5).toList(),
                versionService.list(userId, null, null).stream().limit(4).toList(),
                marketService.list(userId).stream().limit(3).toList(),
                limiter.quota(userId));
    }
}
