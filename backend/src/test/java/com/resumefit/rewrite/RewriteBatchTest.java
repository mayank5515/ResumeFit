package com.resumefit.rewrite;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RewriteBatchTest {

    private static RewriteBatch.Item item(String id, String text) {
        return new RewriteBatch.Item(id, text, List.of(), List.of());
    }

    @Test
    void completeBatchIsValid() {
        RewriteBatch b = new RewriteBatch(List.of(item("exp0-b0", "a"), item("exp0-b1", "b")));
        assertThat(b.problems(List.of("exp0-b0", "exp0-b1"))).isEmpty();
    }

    @Test
    void unknownDuplicateMissingAndEmptyAreReported() {
        RewriteBatch b = new RewriteBatch(List.of(
                item("exp0-b0", "a"), item("exp0-b0", "again"), item("exp9-b9", "x"), item("proj0-b0", " ")));
        assertThat(b.problems(List.of("exp0-b0", "exp0-b1", "proj0-b0")))
                .anyMatch(p -> p.contains("appears more than once"))
                .anyMatch(p -> p.contains("\"exp9-b9\" is not one of the input bullet ids"))
                .anyMatch(p -> p.contains("rewritten is empty for bullet proj0-b0"))
                .anyMatch(p -> p.contains("missing rewrites for bullets [exp0-b1]"));
    }

    @Test
    void nullListMeansEverythingIsMissing() {
        assertThat(new RewriteBatch(null).problems(List.of("exp0-b0"))).containsExactly(
                "missing rewrites for bullets [exp0-b0]; return one entry for every input bullet");
    }
}
