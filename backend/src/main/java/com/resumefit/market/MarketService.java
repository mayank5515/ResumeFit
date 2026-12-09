package com.resumefit.market;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.jd.JdService;
import com.resumefit.jd.JobDescription;
import com.resumefit.jd.JobDescriptionRepository;
import com.resumefit.market.MarketDtos.CreateMarketReportRequest;
import com.resumefit.market.MarketDtos.JdRef;
import com.resumefit.market.MarketDtos.MarketReportDetail;
import com.resumefit.market.MarketDtos.MarketReportSummary;
import com.resumefit.market.MarketDtos.ResumeRef;
import com.resumefit.market.MarketDtos.Summary;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.resume.ResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MarketService {

    private final MarketReportRepository reports;
    private final ResumeService resumeService;
    private final JdService jdService;
    private final JobDescriptionRepository jdRepository;
    private final ResumeRepository resumeRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public MarketReportDetail create(Long userId, CreateMarketReportRequest req) {
        Set<Long> ids = new LinkedHashSet<>(req.jdIds());
        if (ids.size() != req.jdIds().size()) {
            throw new BadRequestException("Pick 3 to 10 different job descriptions (no duplicates)");
        }
        Resume resume = resumeService.find(userId, req.resumeId());
        List<JobDescription> jds = loadOwned(userId, ids);

        List<SkillFrequency> skills = MarketAggregator.aggregate(
                jds.stream().map(jdService::parsed).toList(), resumeService.parsed(resume));

        MarketReport r = new MarketReport();
        r.setUserId(userId);
        r.setResumeId(resume.getId());
        r.setJdIds(ids.toArray(Long[]::new));
        r.setSkillFrequencyJson(objectMapper.valueToTree(skills));
        r = reports.save(r);
        return toDetail(r, resume, jds, skills);
    }

    @Transactional(readOnly = true)
    public List<MarketReportSummary> list(Long userId) {
        Map<Long, Resume> resumes = resumeRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .collect(Collectors.toMap(Resume::getId, Function.identity()));
        return reports.findAllByUserIdOrderByCreatedAtDesc(userId).stream().map(r -> {
            List<SkillFrequency> skills = skills(r);
            Summary s = summarize(skills);
            Resume resume = r.getResumeId() == null ? null : resumes.get(r.getResumeId());
            return new MarketReportSummary(r.getId(), r.getResumeId(), resume == null ? null : resume.getFileName(),
                    r.getJdIds().length, skills.stream().limit(3).map(SkillFrequency::skill).toList(),
                    s.topSkillsCovered(), s.topSkillsTotal(), r.getCreatedAt());
        }).toList();
    }

    @Transactional(readOnly = true)
    public MarketReportDetail get(Long userId, Long id) {
        MarketReport r = find(userId, id);
        Resume resume = r.getResumeId() == null ? null
                : resumeRepository.findByIdAndUserId(r.getResumeId(), userId).orElse(null);
        // JDs deleted since the report was made are simply left out of the list (their counts stay).
        List<JobDescription> jds = jdRepository.findAllByIdInAndUserId(Arrays.asList(r.getJdIds()), userId);
        return toDetail(r, resume, jds, skills(r));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        reports.delete(find(userId, id));
    }

    private MarketReport find(Long userId, Long id) {
        return reports.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Market report", id));
    }

    /** All requested JDs must exist and belong to the user; otherwise 404 (without saying which exist). */
    private List<JobDescription> loadOwned(Long userId, Set<Long> ids) {
        Map<Long, JobDescription> found = jdRepository.findAllByIdInAndUserId(ids, userId).stream()
                .collect(Collectors.toMap(JobDescription::getId, Function.identity()));
        for (Long id : ids) {
            if (!found.containsKey(id)) throw new NotFoundException("Job description", id);
        }
        return ids.stream().map(found::get).toList();
    }

    static Summary summarize(List<SkillFrequency> skills) {
        List<SkillFrequency> top = skills.stream().limit(MarketDtos.TOP_N).toList();
        int covered = (int) top.stream().filter(SkillFrequency::covered).count();
        List<String> missing = skills.stream().filter(s -> !s.covered()).limit(5).map(SkillFrequency::skill).toList();
        return new Summary(covered, top.size(), missing);
    }

    private List<SkillFrequency> skills(MarketReport r) {
        try {
            return objectMapper.readerFor(new TypeReference<List<SkillFrequency>>() {}).readValue(r.getSkillFrequencyJson());
        } catch (IOException e) {
            throw new IllegalStateException("Market report " + r.getId() + " has unreadable data", e);
        }
    }

    private MarketReportDetail toDetail(MarketReport r, Resume resume, List<JobDescription> jds, List<SkillFrequency> skills) {
        return new MarketReportDetail(r.getId(),
                resume == null ? null : new ResumeRef(resume.getId(), resume.getFileName()),
                jds.stream().map(j -> new JdRef(j.getId(), j.getCompany(), j.getRole())).toList(),
                r.getJdIds().length, skills, summarize(skills), r.getCreatedAt());
    }
}
