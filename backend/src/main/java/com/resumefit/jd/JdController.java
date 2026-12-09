package com.resumefit.jd;

import com.resumefit.jd.JdDtos.CreateJdRequest;
import com.resumefit.jd.JdDtos.JdDetail;
import com.resumefit.jd.JdDtos.JdSummary;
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
@RequestMapping("/api/jds")
@RequiredArgsConstructor
public class JdController {

    private final JdService jdService;
    private final CurrentUser currentUser;

    @AiRateLimited
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JdDetail create(@Valid @RequestBody CreateJdRequest request) {
        return jdService.createAndDescribe(currentUser.id(), request);
    }

    @GetMapping
    public List<JdSummary> list() {
        return jdService.list(currentUser.id());
    }

    @GetMapping("/{id}")
    public JdDetail get(@PathVariable Long id) {
        return jdService.get(currentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        jdService.delete(currentUser.id(), id);
    }
}
