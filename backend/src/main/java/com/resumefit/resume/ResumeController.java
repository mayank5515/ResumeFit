package com.resumefit.resume;

import com.resumefit.resume.ResumeDtos.ResumeDetail;
import com.resumefit.resume.ResumeDtos.ResumeSummary;
import com.resumefit.ratelimit.AiRateLimited;
import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/resumes")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resumeService;
    private final CurrentUser currentUser;

    @AiRateLimited
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDetail upload(@RequestParam("file") MultipartFile file) {
        return resumeService.upload(currentUser.id(), file);
    }

    @GetMapping
    public List<ResumeSummary> list() {
        return resumeService.list(currentUser.id());
    }

    @GetMapping("/{id}")
    public ResumeDetail get(@PathVariable Long id) {
        return resumeService.get(currentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        resumeService.delete(currentUser.id(), id);
    }
}
