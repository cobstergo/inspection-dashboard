package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Idempotency dedup cache based on X-Request-ID.
 *
 * <p>Caches processed request IDs to prevent duplicate stats from network retries.</p>
 * <ul>
 *   <li>Cache key: SHA-256 hash of X-Request-ID (memory efficient)</li>
 *   <li>Cache value: track_id</li>
 *   <li>TTL: 24 hours</li>
 *   <li>Max capacity: 500,000 entries</li>
 * </ul>
 *
 * <p>Memory estimate: 500,000 x ~120B ~ 60 MB</p>
 */
@Component
/**
 * In-process cache.
 */
public class IdempotencyCache {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyCache.class);

    private final TTLLRUCache<String, String> cache;

    public IdempotencyCache(
            @Value("${cache.idempotency.ttl-seconds:86400}") int ttlSeconds,
            @Value("${cache.idempotency.max-size:500000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    /**
     * Check if request has already been processed.
     *
     * @param requestId original X-Request-ID
     * @param trackId   tracking ID
     * @return Returns existing trackId for duplicates, otherwise  {@link Optional#empty()}
     */
    public Optional<String> checkAndRecord(String requestId, String trackId) {
        String key = sha256(requestId);
        Optional<String> existing = cache.get(key);
        if (existing.isPresent()) {
            return existing;
        }
        cache.put(key, trackId);
        return Optional.empty();
    }

    /**
     * Check only (do not record).
     */
    /**
     * isDuplicate operation.
     */
    public boolean isDuplicate(String requestId) {
        return cache.containsKey(sha256(requestId));
    }

    /**
     * Clean up expired entries.
     *
     * @return number of cleaned entries
     */
    public int cleanupExpired() {
        return cache.cleanupExpired();
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 algorithm not available", e);
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
