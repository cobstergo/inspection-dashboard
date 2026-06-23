package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 进程内滑动窗口限流器。
 *
 * <p>替代 Redis 限流方案，在进程内实现滑动窗口计数器。</p>
 * <ul>
 *   <li>算法：滑动窗口计数器 (Sliding Window Counter)</li>
 *   <li>窗口大小：60 秒</li>
 *   <li>限流阈值：单客户端 100 次/分钟</li>
 *   <li>最大客户端数：10,000</li>
 * </ul>
 *
 * <p>注意：多实例部署时，限流粒度为"每进程"。如需严格全局限流，
 * 可在 Nginx 层配合 limit_req_zone 做第一层粗粒度限流。</p>
 */
@Component
public class RateLimiter {

    private final int windowSeconds;
    private final int maxRequests;
    private final int maxClients;

    /** 每个客户端维护一个时间戳双端队列 */
    private final ConcurrentHashMap<String, ConcurrentLinkedDeque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimiter(
            @Value("${cache.rate-limiter.window-seconds:60}") int windowSeconds,
            @Value("${cache.rate-limiter.max-requests:100}") int maxRequests,
            @Value("${cache.rate-limiter.max-clients:10000}") int maxClients) {
        this.windowSeconds = windowSeconds;
        this.maxRequests = maxRequests;
        this.maxClients = maxClients;
    }

    /**
     * 检查是否允许请求。
     *
     * @param clientId 客户端标识（如 IP 或 API Key）
     * @return true 允许，false 触发限流
     */
    public boolean isAllowed(String clientId) {
        long now = System.currentTimeMillis();
        long cutoff = now - windowSeconds * 1000L;

        ConcurrentLinkedDeque<Long> deque = getOrCreateDeque(clientId);
        clearExpired(deque, cutoff);

        if (deque.size() >= maxRequests) {
            return false;
        }

        deque.offerLast(now);
        return true;
    }

    /**
     * 获取某客户端的剩余配额。
     *
     * @param clientId 客户端标识
     * @return 当前窗口内剩余可用请求次数
     */
    public int getRemaining(String clientId) {
        ConcurrentLinkedDeque<Long> deque = buckets.get(clientId);
        if (deque == null) {
            return maxRequests;
        }

        long cutoff = System.currentTimeMillis() - windowSeconds * 1000L;
        clearExpired(deque, cutoff);
        return Math.max(0, maxRequests - deque.size());
    }

    // ---- private helpers ----

    /**
     * 获取或创建客户端的请求时间戳队列。
     * 当客户端数量超过上限时，淘汰最不活跃的客户端。
     */
    private ConcurrentLinkedDeque<Long> getOrCreateDeque(String clientId) {
        return buckets.computeIfAbsent(clientId, k -> {
            if (buckets.size() >= maxClients) {
                evictOldestClient();
            }
            return new ConcurrentLinkedDeque<>();
        });
    }

    /**
     * 淘汰最后活跃时间最早的客户端。
     */
    private void evictOldestClient() {
        String oldestKey = null;
        long oldestTime = Long.MAX_VALUE;

        for (var entry : buckets.entrySet()) {
            Long lastActive = entry.getValue().peekLast();
            if (lastActive != null && lastActive < oldestTime) {
                oldestTime = lastActive;
                oldestKey = entry.getKey();
            }
        }

        if (oldestKey != null) {
            buckets.remove(oldestKey);
        }
    }

    /**
     * 清理队列中过期的时间戳。
     */
    private void clearExpired(ConcurrentLinkedDeque<Long> deque, long cutoff) {
        while (!deque.isEmpty() && deque.peekFirst() != null && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }
    }
}
