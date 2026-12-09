package com.resumefit.proof;

import com.resumefit.proof.ProofService.ProofResponse;
import com.resumefit.ratelimit.AiRateLimited;
import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProofController {

    private final ProofService proofService;
    private final CurrentUser currentUser;

    /** {@code ?regenerate=true} skips the cached answer. */
    @AiRateLimited
    @PostMapping("/api/analyses/{id}/proof")
    public ProofResponse proof(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean regenerate) {
        return proofService.generate(currentUser.id(), id, regenerate);
    }
}
