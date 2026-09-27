package com.inspectstats.common;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link RateLimiter} 的行为测试。
 *
 * <p>限流器的两类典型错误是「限不住」与「误伤」：前者让设备群把服务打满，
 * 后者把正常设备挡在门外。这里把窗口内、窗口外、按 key 隔离三种情况钉住。</p>
 */
class RateLimiterTest {

    @Test
    @DisplayName("窗口内放行到上限，之后拒绝")
    void shouldAllowUpToLimit() {
        RateLimiter limiter = new RateLimiter(3, 60_000);

        assertTrue(limiter.tryAcquire("device-a"));
        assertTrue(limiter.tryAcquire("device-a"));
        assertTrue(limiter.tryAcquire("device-a"));
        assertFalse(limiter.tryAcquire("device-a"), "超过上限的请求应被拒绝");
    }

    @Test
    @DisplayName("按 key 隔离：一台设备打满不影响其它设备")
    void shouldIsolateKeys() {
        RateLimiter limiter = new RateLimiter(1, 60_000);

        assertTrue(limiter.tryAcquire("device-a"));
        assertFalse(limiter.tryAcquire("device-a"));

        assertTrue(limiter.tryAcquire("device-b"), "别的设备应有自己的配额");
        assertTrue(limiter.tryAcquire("device-c"));
        assertTrue(limiter.trackedKeys() >= 3, "每个来源一个计数器");
    }

    @Test
    @DisplayName("窗口过期后重新放行")
    void shouldResetAfterWindow() throws InterruptedException {
        RateLimiter limiter = new RateLimiter(1, 50);

        assertTrue(limiter.tryAcquire("device-a"));
        assertFalse(limiter.tryAcquire("device-a"));

        Thread.sleep(80);
        assertTrue(limiter.tryAcquire("device-a"), "新窗口应重新给配额");
    }

    @Test
    @DisplayName("非法参数不改变语义：上限至少为 1、窗口至少为 1ms")
    void shouldClampConstructorArguments() {
        RateLimiter limiter = new RateLimiter(0, 0);

        assertTrue(limiter.tryAcquire("device-a"));
        assertFalse(limiter.tryAcquire("device-a"));
    }
}
