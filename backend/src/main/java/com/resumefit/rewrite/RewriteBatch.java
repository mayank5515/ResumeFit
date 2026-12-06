package com.resumefit.rewrite;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What the LLM returns for a rewrite request. The original text is deliberately not part of it. */
public record RewriteBatch(List<Item> rewrites) {

    public record Item(String sourceBulletId, String rewritten, List<String> keywordsAdded, List<String> unsupportedClaims) {}

    /** Every requested bullet exactly once, no unknown ids, no empty rewrites. Messages go back to the model. */
    public List<String> problems(List<String> requestedIds) {
        List<String> p = new ArrayList<>();
        List<Item> items = rewrites == null ? List.of() : rewrites;
        Set<String> requested = new HashSet<>(requestedIds);
        Set<String> seen = new HashSet<>();
        for (Item item : items) {
            String id = item.sourceBulletId();
            if (id == null || !requested.contains(id)) {
                p.add("sourceBulletId \"" + id + "\" is not one of the input bullet ids; copy ids exactly");
            } else if (!seen.add(id)) {
                p.add("bullet " + id + " appears more than once; return one entry per bullet");
            }
            if (item.rewritten() == null || item.rewritten().isBlank()) {
                p.add("rewritten is empty for bullet " + id + "; return the original text if it can't be improved");
            }
        }
        Set<String> missing = new LinkedHashSet<>(requestedIds);
        missing.removeAll(seen);
        if (!missing.isEmpty()) {
            p.add("missing rewrites for bullets " + missing + "; return one entry for every input bullet");
        }
        return p;
    }
}
