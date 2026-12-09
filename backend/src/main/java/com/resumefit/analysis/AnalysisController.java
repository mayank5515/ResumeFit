package com.resumefit.analysis;

import com.resumefit.analysis.AnalysisDtos.AnalysisDetail;
import com.resumefit.analysis.AnalysisDtos.AnalysisSummary;
import com.resumefit.analysis.AnalysisDtos.CreateAnalysisRequest;
import com.resumefit.ratelimit.AiRateLimited;
import com.resumefit.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;
    private final CurrentUser currentUser;

    @AiRateLimited
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AnalysisDetail create(@Valid @RequestBody CreateAnalysisRequest request) {
        return analysisService.create(currentUser.id(), request);
    }

    @GetMapping
    public List<AnalysisSummary> list() {
        return analysisService.list(currentUser.id());
    }

    @GetMapping("/{id}")
    public AnalysisDetail get(@PathVariable Long id) {
        return analysisService.get(currentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        analysisService.delete(currentUser.id(), id);
    }
}
