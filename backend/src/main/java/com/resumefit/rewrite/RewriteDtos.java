package com.resumefit.rewrite;

import jakarta.validation.constraints.Size;

import java.util.List;

public final class RewriteDtos {

    private RewriteDtos() {}

    /** Optional body: rewrite only these bullets. Omit (or send no body) to rewrite all bullets. */
    public record RewriteRequest(@Size(max = RewriteService.MAX_BULLETS) List<String> bulletIds) {}

    public record RewritesResponse(Long analysisId, List<BulletRewrite> rewrites) {}
}
