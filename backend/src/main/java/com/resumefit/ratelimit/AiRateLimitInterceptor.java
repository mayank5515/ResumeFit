package com.resumefit.ratelimit;

import com.resumefit.common.error.ApiErrorWriter;
import com.resumefit.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Applies the per-user AI quota to handlers marked {@link AiRateLimited}. Every attempt counts,
 * including ones that later fail, so the quota can't be bypassed by sending files the AI rejects.
 */
@Component
@RequiredArgsConstructor
public class AiRateLimitInterceptor implements HandlerInterceptor {

    public static final String LIMIT_HEADER = "X-RateLimit-Limit";
    public static final String REMAINING_HEADER = "X-RateLimit-Remaining";

    private final AiRateLimiter limiter;
    private final ApiErrorWriter errorWriter;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod hm) || !hm.hasMethodAnnotation(AiRateLimited.class)) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal user)) return true; // security answers 401

        AiRateLimiter.Result r = limiter.tryConsume(user.id());
        response.setHeader(LIMIT_HEADER, String.valueOf(limiter.limit()));
        response.setHeader(REMAINING_HEADER, String.valueOf(r.remaining()));
        if (r.allowed()) return true;

        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(r.retryAfterSeconds()));
        errorWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS,
                "You've used your " + limiter.limit() + " AI requests for this hour. Try again in "
                        + humanize(r.retryAfterSeconds()) + ".");
        return false;
    }

    static String humanize(long seconds) {
        if (seconds < 60) return seconds + (seconds == 1 ? " second" : " seconds");
        long minutes = (seconds + 59) / 60;
        return minutes + (minutes == 1 ? " minute" : " minutes");
    }
}
