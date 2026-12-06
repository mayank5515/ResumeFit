package com.resumefit.version;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.common.error.BadRequestException;
import com.resumefit.common.error.NotFoundException;
import com.resumefit.jd.JdService;
import com.resumefit.jd.JobDescription;
import com.resumefit.jd.JobDescriptionRepository;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeRepository;
import com.resumefit.resume.ResumeService;
import com.resumefit.version.VersionDtos.CreateVersionRequest;
import com.resumefit.version.VersionDtos.DiffResponse;
import com.resumefit.version.VersionDtos.Side;
import com.resumefit.version.VersionDtos.VersionDetail;
import com.resumefit.version.VersionDtos.VersionSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VersionService {

    private static final Pattern ORIGINAL_REF = Pattern.compile("^original:(\\d+)$");
    private static final Pattern VERSION_REF = Pattern.compile("^\\d+$");

    private final ResumeVersionRepository versions;
    private final ResumeService resumeService;
    private final JdService jdService;
    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jdRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public VersionDetail create(Long userId, CreateVersionRequest req) {
        Resume resume = resumeService.find(userId, req.resumeId());
        JobDescription jd = req.jdId() == null ? null : jdService.find(userId, req.jdId());

        ParsedResume base;
        if (req.parentVersionId() != null) {
            ResumeVersion parent = find(userId, req.parentVersionId());
            if (!parent.getResumeId().equals(resume.getId())) {
                throw new BadRequestException("The parent version belongs to a different resume");
            }
            base = content(parent);
        } else {
            base = resumeService.parsed(resume);
        }

        ParsedResume content;
        try {
            content = VersionContent.apply(base, req.acceptedRewrites().stream()
                    .map(a -> new VersionContent.Replacement(a.sourceBulletId(), a.rewritten()))
                    .toList());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        }

        ResumeVersion v = new ResumeVersion();
        v.setUserId(userId);
        v.setResumeId(resume.getId());
        v.setJdId(jd == null ? null : jd.getId());
        v.setLabel(req.label().strip());
        v.setParentVersionId(req.parentVersionId());
        v.setContentJson(objectMapper.valueToTree(content));
        v = versions.save(v);
        return toDetail(v, resume, jd, content);
    }

    @Transactional(readOnly = true)
    public List<VersionSummary> list(Long userId, Long resumeId, Long jdId) {
        Map<Long, Resume> resumes = resumeRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .collect(Collectors.toMap(Resume::getId, Function.identity()));
        Map<Long, JobDescription> jds = jdRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .collect(Collectors.toMap(JobDescription::getId, Function.identity()));
        List<ResumeVersion> all = versions.findAllByUserIdOrderByCreatedAtDesc(userId);
        Map<Long, String> labels = all.stream().collect(Collectors.toMap(ResumeVersion::getId, ResumeVersion::getLabel));
        Map<Long, ParsedResume> originals = new java.util.HashMap<>();

        return all.stream()
                .filter(v -> resumeId == null || v.getResumeId().equals(resumeId))
                .filter(v -> jdId == null || jdId.equals(v.getJdId()))
                .map(v -> {
                    Resume r = resumes.get(v.getResumeId());
                    JobDescription jd = v.getJdId() == null ? null : jds.get(v.getJdId());
                    ParsedResume original = originals.computeIfAbsent(v.getResumeId(), id -> resumeService.parsed(r));
                    int changed = DiffService.diff(original, content(v)).stats().changed();
                    return new VersionSummary(v.getId(), v.getLabel(), v.getResumeId(), r.getFileName(),
                            v.getJdId(), jd == null ? null : jd.getCompany(), jd == null ? null : jd.getRole(),
                            v.getParentVersionId(), v.getParentVersionId() == null ? null : labels.get(v.getParentVersionId()),
                            changed, v.getCreatedAt());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public VersionDetail get(Long userId, Long id) {
        ResumeVersion v = find(userId, id);
        Resume resume = resumeService.find(userId, v.getResumeId());
        JobDescription jd = v.getJdId() == null ? null : jdRepository.findByIdAndUserId(v.getJdId(), userId).orElse(null);
        return toDetail(v, resume, jd, content(v));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        versions.delete(find(userId, id));
    }

    /**
     * @param from / to a version id ("12") or the original resume ("original:5")
     */
    @Transactional(readOnly = true)
    public DiffResponse diff(Long userId, String from, String to) {
        Resolved left = resolve(userId, from);
        Resolved right = resolve(userId, to);
        DiffService.Result d = DiffService.diff(left.content(), right.content());
        return new DiffResponse(left.side(), right.side(), d.leftText(), d.rightText(), d.changes(), d.stats());
    }

    private record Resolved(Side side, ParsedResume content) {}

    private Resolved resolve(Long userId, String ref) {
        String r = ref == null ? "" : ref.strip();
        Matcher original = ORIGINAL_REF.matcher(r);
        if (original.matches()) {
            Resume resume = resumeService.find(userId, Long.valueOf(original.group(1)));
            return new Resolved(new Side("ORIGINAL", resume.getId(), "Original · " + resume.getFileName()),
                    resumeService.parsed(resume));
        }
        if (VERSION_REF.matcher(r).matches()) {
            ResumeVersion v = find(userId, Long.valueOf(r));
            return new Resolved(new Side("VERSION", v.getId(), v.getLabel()), content(v));
        }
        throw new BadRequestException("Use a version id or original:<resumeId> (got \"" + ref + "\")");
    }

    public ResumeVersion find(Long userId, Long id) {
        return versions.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Version", id));
    }

    private ParsedResume content(ResumeVersion v) {
        try {
            return objectMapper.treeToValue(v.getContentJson(), ParsedResume.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored version " + v.getId() + " has unreadable content", e);
        }
    }

    private VersionDetail toDetail(ResumeVersion v, Resume resume, JobDescription jd, ParsedResume content) {
        return new VersionDetail(v.getId(), v.getLabel(), resume.getId(), resume.getFileName(),
                jd == null ? null : jd.getId(), jd == null ? null : jd.getCompany(), jd == null ? null : jd.getRole(),
                v.getParentVersionId(), content, v.getCreatedAt());
    }
}
