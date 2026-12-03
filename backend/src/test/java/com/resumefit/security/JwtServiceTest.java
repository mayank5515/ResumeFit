package com.resumefit.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-at-least-thirty-two-bytes!";
    private final Instant now = Instant.parse("2026-12-03T10:00:00Z");

    @Test
    void issuedTokenParsesBackToSamePrincipal() {
        JwtService jwt = new JwtService(new JwtProperties(SECRET, 60), Clock.fixed(now, ZoneOffset.UTC));

        JwtService.IssuedToken issued = jwt.issue(42L, "a@b.dev");

        assertThat(issued.expiresAt()).isEqualTo(now.plus(Duration.ofMinutes(60)));
        assertThat(jwt.parse(issued.token())).contains(new UserPrincipal(42L, "a@b.dev"));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = new JwtService(new JwtProperties(SECRET, 60), Clock.fixed(now, ZoneOffset.UTC))
                .issue(1L, "a@b.dev").token();
        JwtService later = new JwtService(new JwtProperties(SECRET, 60),
                Clock.fixed(now.plus(Duration.ofMinutes(61)), ZoneOffset.UTC));

        assertThat(later.parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithOtherKeyIsRejected() {
        String token = new JwtService(new JwtProperties("another-secret-that-is-also-32-bytes-long", 60))
                .issue(1L, "a@b.dev").token();

        assertThat(new JwtService(new JwtProperties(SECRET, 60)).parse(token)).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        JwtService jwt = new JwtService(new JwtProperties(SECRET, 60));
        assertThat(jwt.parse("not-a-jwt")).isEmpty();
        assertThat(jwt.parse("")).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtProperties("too-short", 60))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
