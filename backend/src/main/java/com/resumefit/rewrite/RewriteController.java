package com.resumefit.rewrite;

import com.resumefit.rewrite.RewriteDtos.RewriteRequest;
import com.resumefit.rewrite.RewriteDtos.RewritesResponse;
import com.resumefit.ratelimit.AiRateLimited;
import com.resumefit.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RewriteController {

    private final RewriteService rewriteService;
    private final CurrentUser currentUser;

    /**
     * Body is optional: {@code {"bulletIds": ["exp0-b1"]}} rewrites only those bullets.
     * {@code ?regenerate=true} skips the cached answer.
     */
    @AiRateLimited
    @PostMapping("/api/analyses/{id}/rewrites")
    public RewritesResponse rewrite(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean regenerate,
                                    @Valid @RequestBody(required = false) RewriteRequest request) {
        return rewriteService.generate(currentUser.id(), id, request == null ? null : request.bulletIds(), regenerate);
    }
}
