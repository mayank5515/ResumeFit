package com.resumefit.proof;

import com.resumefit.proof.ProofService.ProofResponse;
import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProofController {

    private final ProofService proofService;
    private final CurrentUser currentUser;

    @PostMapping("/api/analyses/{id}/proof")
    public ProofResponse proof(@PathVariable Long id) {
        return proofService.generate(currentUser.id(), id);
    }
}
