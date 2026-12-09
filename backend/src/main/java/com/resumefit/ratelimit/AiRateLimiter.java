package com.resumefit.ratelimit;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * One token bucket per user (Bucket4j): capacity N, refilled gradually at N per hour, so a user
 * can burst up to N requests and then gets one back every 60/N minutes.
 * <p>
 * Buckets live in memory, which is right for a single backend instance. With several instances,
 * swap the map for Bucket4j's Redis-backed proxy manager so all instances share one quota.
 */
@Component
public class AiRateLimiter {

    private final int limit;
    private final Map<Long, Bucket> buckets = new ConcurrentHashMap<>();

    public AiRateLimiter(RateLimitProperties props) {
        this.limit = props.aiRequestsPerHour();
    }

    public record Result(boolean allowed, long remaining, long retryAfterSeconds) {}

    public record Quota(int limit, long remaining, long secondsUntilNext) {}

    public Result tryConsume(Long userId) {
        ConsumptionProbe probe = bucket(userId).tryConsumeAndReturnRemaining(1);
        return new Result(probe.isConsumed(), probe.getRemainingTokens(), seconds(probe.getNanosToWaitForRefill()));
    }

    public Quota quota(Long userId) {
        Bucket b = bucket(userId);
        long remaining = b.getAvailableTokens();
        long wait = remaining > 0 ? 0 : seconds(b.estimateAbilityToConsume(1).getNanosToWaitForRefill());
        return new Quota(limit, remaining, wait);
    }

    public int limit() {
        return limit;
    }

    private Bucket bucket(Long userId) {
        return buckets.computeIfAbsent(userId, id -> Bucket.builder()
                .addLimit(l -> l.capacity(limit).refillGreedy(limit, Duration.ofHours(1)))
                .build());
    }

    private static long seconds(long nanos) {
        return nanos <= 0 ? 0 : Math.max(1, (long) Math.ceil(nanos / (double) TimeUnit.SECONDS.toNanos(1)));
    }
}
