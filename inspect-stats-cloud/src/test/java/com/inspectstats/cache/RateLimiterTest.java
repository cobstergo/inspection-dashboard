package com.inspectstats.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RateLimiter 滑动窗口限流器测试。
 */
class RateLimiterTest {

    private RateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new RateLimiter(60, 5, 100); // 60s window, 5 req max
    }

    @Test
    void shouldAllowRequestsWithinLimit() {
        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.isAllowed("client-1"), "request " + i + " should pass");
        }
    }

    @Test
    void shouldBlockWhenExceedLimit() {
        for (int i = 0; i < 5; i++) {
            limiter.isAllowed("client-1");
        }
        assertFalse(limiter.isAllowed("client-1"));
    }

    @Test
    void shouldTrackPerClient() {
        for (int i = 0; i < 5; i++) {
            limiter.isAllowed("client-A");
        }
        // client-B should still have full quota
        assertTrue(limiter.isAllowed("client-B"));
        // client-A is blocked
        assertFalse(limiter.isAllowed("client-A"));
    }

    @Test
    void shouldReportRemainingQuota() {
        limiter.isAllowed("c1");
        limiter.isAllowed("c1");
        assertEquals(3, limiter.getRemaining("c1"));
    }

    @Test
    void shouldReturnMaxForUnknownClient() {
        assertEquals(5, limiter.getRemaining("unknown"));
    }
}
