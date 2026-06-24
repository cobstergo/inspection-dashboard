package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * In-process sliding window rate limiter.
 *
 * <p>In-process sliding window counter as an alternative to Redis rate limiting.</p>
 * <ul>
 *   <li>Algorithm: sliding window counter</li>
 *   <li>Window size: 60 seconds</li>
 *   <li>Rate limit: 100 requests/minute per client</li>
 *   <li>Max clients: 10,000</li>
 * </ul>
 *
 * <p>Note: in multi-instance deployments, rate limiting is per-process. For strict global limiting,
 * use nginx limit_req_zone as a first coarse-grained layer.</p>
 */
@Component
public class RateLimiter {

    private final int windowSeconds;
    private final int maxRequests;
    private final int maxClients;

    /** Per-client double-ended queue of timestamps */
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
     * Check if request is allowed.
     *
     * @param clientId client identifier (e.g. IP or API key)
     * @return true if allowed, false if rate limited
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
     * Get remaining quota for a client.
     *
     * @param clientId client identifier
     * @return remaining requests in current window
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
     * Get or create the client request timestamp queue.
     * Evict the least active client when capacity is exceeded.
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
     * Evict the client with the oldest last-active time.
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
     * Remove expired timestamps from the queue.
     */
    private void clearExpired(ConcurrentLinkedDeque<Long> deque, long cutoff) {
        while (!deque.isEmpty() && deque.peekFirst() != null && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }
    }
}
