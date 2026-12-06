package com.resumefit.rewrite;

import java.util.List;

/** One rewrite as stored and returned. {@code original} always comes from the stored resume, never from the AI. */
public record BulletRewrite(
        String sourceBulletId,
        String original,
        String rewritten,
        List<String> keywordsAdded,
        List<String> unsupportedClaims) {

    public boolean hasUnsupportedClaims() {
        return unsupportedClaims != null && !unsupportedClaims.isEmpty();
    }
}
