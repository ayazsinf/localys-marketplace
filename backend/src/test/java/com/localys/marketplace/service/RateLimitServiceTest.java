package com.localys.marketplace.service;

import com.localys.marketplace.config.RateLimitFilterAccess;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitServiceTest {

    private final AtomicLong now = new AtomicLong(Instant.parse("2026-12-20T10:00:00Z").toEpochMilli());
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(now.get()); }
    };

    @Test
    void refusesOverTheLimitUntilTheOldestHitLeavesTheWindow() {
        RateLimitService limiter = new RateLimitService(true, clock);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("k", 3, Duration.ofMinutes(1))).isZero();
            now.addAndGet(1_000);
        }
        long retry = limiter.tryAcquire("k", 3, Duration.ofMinutes(1));
        assertThat(retry).isBetween(55L, 60L);
        assertThat(limiter.tryAcquire("other", 3, Duration.ofMinutes(1))).isZero();

        now.addAndGet(retry * 1_000);
        assertThat(limiter.tryAcquire("k", 3, Duration.ofMinutes(1))).isZero();
    }

    @Test
    void cleanupForgetsIdleKeys() {
        RateLimitService limiter = new RateLimitService(true, clock);
        limiter.tryAcquire("k", 3, Duration.ofMinutes(1));

        now.addAndGet(Duration.ofHours(2).toMillis());
        limiter.cleanup();

        assertThat(limiter.trackedKeys()).isZero();
    }

    @Test
    void disabledLimiterAllowsEverything() {
        RateLimitService limiter = new RateLimitService(false, clock);
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("k", 1, Duration.ofMinutes(1))).isZero();
        }
    }

    @Test
    void theFilterAnswers429WithRetryAfterOnceAnIpExceedsTheSignUpLimit() throws Exception {
        RateLimitService limiter = new RateLimitService(true, clock);
        var filter = RateLimitFilterAccess.create(limiter);

        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse ok = run(filter, "POST", "/auth/register", "203.0.113.7");
            assertThat(ok.getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse refused = run(filter, "POST", "/auth/register", "203.0.113.7");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isNotBlank();
        assertThat(refused.getContentAsString()).contains("RATE_LIMITED");

        assertThat(run(filter, "POST", "/auth/register", "198.51.100.9").getStatus()).isEqualTo(200);
        assertThat(run(filter, "GET", "/api/products", "203.0.113.7").getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse run(jakarta.servlet.Filter filter, String method, String path, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
