package com.resumefit.ratelimit;

import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** For the sidebar meter. Reading the quota doesn't use any of it. */
@RestController
@RequiredArgsConstructor
public class QuotaController {

    private final AiRateLimiter limiter;
    private final CurrentUser currentUser;

    @GetMapping("/api/quota")
    public AiRateLimiter.Quota quota() {
        return limiter.quota(currentUser.id());
    }
}
