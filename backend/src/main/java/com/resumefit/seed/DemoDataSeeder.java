package com.resumefit.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumefit.auth.User;
import com.resumefit.auth.UserRepository;
import com.resumefit.jd.JobDescription;
import com.resumefit.jd.JobDescriptionRepository;
import com.resumefit.jd.ParsedJd;
import com.resumefit.market.MarketAggregator;
import com.resumefit.market.MarketReport;
import com.resumefit.market.MarketReportRepository;
import com.resumefit.resume.ParsedResume;
import com.resumefit.resume.Resume;
import com.resumefit.resume.ResumeExtraction;
import com.resumefit.resume.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Creates a demo account on startup when {@code SEED_DEMO_DATA=true}: one resume, three job
 * descriptions (fictional companies) and a market report.
 * <p>
 * It needs <b>no AI key</b>: the documents are inserted already parsed (from {@code resources/seed}).
 * Their embeddings are left empty and computed automatically the first time an analysis needs them.
 * It's idempotent: if the demo user already exists, nothing happens.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    public record SeedJd(String company, String role, String rawText, ParsedJd parsed) {}

    private final SeedProperties props;
    private final UserRepository users;
    private final ResumeRepository resumes;
    private final JobDescriptionRepository jds;
    private final MarketReportRepository reports;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        if (props.password() == null || props.password().length() < 8) {
            log.warn("seed skipped: set SEED_DEMO_PASSWORD (8+ characters) to create the demo account");
            return;
        }
        String email = props.email().strip().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            log.info("seed skipped: demo account {} already exists", email);
            return;
        }

        User user = new User();
        user.setEmail(email);
        user.setDisplayName("Alex Morgan (demo)");
        user.setPasswordHash(passwordEncoder.encode(props.password()));
        user = users.save(user);

        ParsedResume parsedResume = ParsedResume.from(read("seed/demo-resume.json", new TypeReference<ResumeExtraction>() {}));
        Resume resume = new Resume();
        resume.setUserId(user.getId());
        resume.setFileName("alex-morgan-resume.pdf");
        resume.setRawText(text("seed/demo-resume.txt"));
        resume.setParsedJson(objectMapper.valueToTree(parsedResume));
        resume = resumes.save(resume); // embedding computed on first analysis

        List<SeedJd> seedJds = read("seed/demo-jds.json", new TypeReference<List<SeedJd>>() {});
        List<Long> jdIds = new ArrayList<>();
        List<ParsedJd> parsedJds = new ArrayList<>();
        for (SeedJd s : seedJds) {
            ParsedJd parsed = s.parsed().cleaned();
            JobDescription jd = new JobDescription();
            jd.setUserId(user.getId());
            jd.setCompany(s.company());
            jd.setRole(s.role());
            jd.setRawText(s.rawText());
            jd.setParsedJson(objectMapper.valueToTree(parsed));
            jdIds.add(jds.save(jd).getId());
            parsedJds.add(parsed);
        }

        MarketReport report = new MarketReport();
        report.setUserId(user.getId());
        report.setResumeId(resume.getId());
        report.setJdIds(jdIds.toArray(Long[]::new));
        report.setSkillFrequencyJson(objectMapper.valueToTree(MarketAggregator.aggregate(parsedJds, parsedResume)));
        reports.save(report);

        log.info("seed: created demo account {} with 1 resume, {} job descriptions and a market report",
                email, seedJds.size());
    }

    private <T> T read(String path, TypeReference<T> type) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return objectMapper.readValue(in, type);
        }
    }

    private static String text(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        }
    }
}
