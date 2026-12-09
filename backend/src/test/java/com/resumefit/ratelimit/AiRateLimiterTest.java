package com.resumefit.ratelimit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiRateLimiterTest {

    @Test
    void allowsTheLimitThenRejectsWithRetryAfter() {
        AiRateLimiter limiter = new AiRateLimiter(new RateLimitProperties(3));
        assertThat(limiter.tryConsume(1L).remaining()).isEqualTo(2);
        assertThat(limiter.tryConsume(1L).remaining()).isEqualTo(1);
        assertThat(limiter.tryConsume(1L).allowed()).isTrue();

        AiRateLimiter.Result rejected = limiter.tryConsume(1L);
        assertThat(rejected.allowed()).isFalse();
        // 3 per hour, refilled gradually: the next token is ~20 minutes away.
        assertThat(rejected.retryAfterSeconds()).isBetween(1100L, 1200L);
        assertThat(limiter.quota(1L)).satisfies(q -> {
            assertThat(q.limit()).isEqualTo(3);
            assertThat(q.remaining()).isZero();
            assertThat(q.secondsUntilNext()).isPositive();
        });
    }

    @Test
    void usersHaveSeparateBuckets() {
        AiRateLimiter limiter = new AiRateLimiter(new RateLimitProperties(1));
        assertThat(limiter.tryConsume(1L).allowed()).isTrue();
        assertThat(limiter.tryConsume(1L).allowed()).isFalse();
        assertThat(limiter.tryConsume(2L).allowed()).isTrue();
        assertThat(limiter.quota(3L).remaining()).isEqualTo(1);
    }

    @Test
    void readingTheQuotaDoesNotUseIt() {
        AiRateLimiter limiter = new AiRateLimiter(new RateLimitProperties(2));
        limiter.quota(1L);
        limiter.quota(1L);
        assertThat(limiter.quota(1L).remaining()).isEqualTo(2);
        assertThat(limiter.quota(1L).secondsUntilNext()).isZero();
    }

    @Test
    void retryMessageIsHumanReadable() {
        assertThat(AiRateLimitInterceptor.humanize(1)).isEqualTo("1 second");
        assertThat(AiRateLimitInterceptor.humanize(45)).isEqualTo("45 seconds");
        assertThat(AiRateLimitInterceptor.humanize(60)).isEqualTo("1 minute");
        assertThat(AiRateLimitInterceptor.humanize(1150)).isEqualTo("20 minutes");
    }
}
