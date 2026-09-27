package com.inspectstats.common;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 进程内固定窗口限流器。
 *
 * <p>面向的场景是「设备群一起回来」：现场断网恢复、或者一批设备同时开机时，
 * 上报会在几秒内集中打到服务端。没有限流，数据库连接池与线程池会被瞬间打满，
 * 表现为整站不可用，而不是「部分请求变慢」。</p>
 *
 * <p>为什么不用 Redis 之类的集中式限流：本服务目前是单体部署、无中间件依赖
 * （见 CLAUDE.md 的技术栈约定）。多实例部署时需要换成共享存储的实现，
 * 那时把本类替换掉即可 —— 调用方只依赖 {@link #tryAcquire(String)} 这一个语义。</p>
 *
 * <p><b>窗口语义</b>：固定窗口（不是滑动窗口），实现简单、内存占用可控。
 * 代价是窗口边界处最多允许 2 倍速率通过 —— 对「防打满」这个目的足够，
 * 对精确计费的场景不够。</p>
 */
public class RateLimiter {

    /** 每个 key 的计数器 */
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /** 窗口长度 */
    private final long windowMillis;

    /** 每个窗口允许的请求数 */
    private final int limit;

    /** 上次清理过期计数器的时间 */
    private volatile long lastSweepMillis;

    /** 清理间隔：避免每次请求都遍历整个 Map */
    private static final long SWEEP_INTERVAL_MILLIS = Duration.ofMinutes(5).toMillis();

    /**
     * 构造限流器。
     *
     * @param limit        每个窗口允许的请求数；小于 1 时视为 1
     * @param windowMillis 窗口长度（毫秒）；小于 1 时视为 1
     */
    public RateLimiter(int limit, long windowMillis) {
        this.limit = Math.max(1, limit);
        this.windowMillis = Math.max(1L, windowMillis);
        this.lastSweepMillis = System.currentTimeMillis();
    }

    /**
     * 尝试获取一个配额。
     *
     * @param key 限流维度，通常用调用方 IP 或 X-Client-ID
     * @return true 表示放行；false 表示该 key 在当前窗口内已超限，调用方应返回 429
     */
    public boolean tryAcquire(String key) {
        long now = System.currentTimeMillis();
        sweepIfDue(now);
        Window window = windows.compute(key, (k, existing) -> {
            if (existing == null || now - existing.startMillis >= windowMillis) {
                return new Window(now);
            }
            return existing;
        });
        return window.count.incrementAndGet() <= limit;
    }

    /**
     * 当前被跟踪的 key 数量，用于观测与测试。
     *
     * @return key 数量
     */
    public int trackedKeys() {
        return windows.size();
    }

    /**
     * 清理已经过期的计数器，防止 key 无限增长（每个来源 IP 一个 key）。
     *
     * @param now 当前时间戳（毫秒）
     */
    private void sweepIfDue(long now) {
        if (now - lastSweepMillis < SWEEP_INTERVAL_MILLIS) {
            return;
        }
        lastSweepMillis = now;
        windows.entrySet().removeIf(entry -> now - entry.getValue().startMillis >= windowMillis);
    }

    /** 一个固定窗口内的计数器 */
    private static final class Window {

        /** 窗口起始时间（毫秒） */
        private final long startMillis;

        /** 窗口内已通过的请求数 */
        private final AtomicInteger count = new AtomicInteger();

        /**
         * 构造窗口。
         *
         * @param startMillis 窗口起始时间（毫秒）
         */
        private Window(long startMillis) {
            this.startMillis = startMillis;
        }
    }
}
