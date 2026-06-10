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
     * @param clientId 客户端标识
     * @return 是否允许
     */
    public boolean isAllowed(String clientId) {
        long now = System.currentTimeMillis();
        long cutoff = now - windowSeconds * 1000L;

        ConcurrentLinkedDeque<Long> deque = buckets.computeIfAbsent(clientId, k -> {
            // 控制客户端数量上限
            if (buckets.size() >= maxClients) {
                // 淘汰最不活跃的客户端
                String oldest = null;
                long oldestTime = Long.MAX_VALUE;
                for (var entry : buckets.entrySet()) {
                    var d = entry.getValue();
                    Long last = d.peekLast();
                    if (last != null && last < oldestTime) {
                        oldestTime = last;
                        oldest = entry.getKey();
                    }
                }
                if (oldest != null) {
                    buckets.remove(oldest);
                }
            }
            return new ConcurrentLinkedDeque<>();
        });

        // 清理过期时间戳
        while (!deque.isEmpty() && deque.peekFirst() != null && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }

        // 判断是否超限
        if (deque.size() >= maxRequests) {
            return false;
        }

        // 记录本次请求
        deque.offerLast(now);
        return true;
    }

    /**
     * 获取某客户端的剩余配额。
     */
    public int getRemaining(String clientId) {
        ConcurrentLinkedDeque<Long> deque = buckets.get(clientId);
        if (deque == null) return maxRequests;

        long cutoff = System.currentTimeMillis() - windowSeconds * 1000L;
        while (!deque.isEmpty() && deque.peekFirst() != null && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }
        int remaining = maxRequests - deque.size();
        return Math.max(0, remaining);
    }
}
