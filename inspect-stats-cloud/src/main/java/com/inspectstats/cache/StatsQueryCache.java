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
 * Stats query result cache (optional enhancement).
 *
 * <p>Caches stats query responses to reduce DB aggregation load.</p>
 * <ul>
 *   <li>Cache key: endpoint path + params hash</li>
 *   <li>TTL: 1 minute</li>
 *   <li>Max capacity: 5,000 entries</li>
 * </ul>
 *
 * <p>Note: only caches GET stats query endpoints.</p>
 */
@Component
public class StatsQueryCache {

    private static final Logger log = LoggerFactory.getLogger(StatsQueryCache.class);

    private final TTLLRUCache<String, String> cache;

    public StatsQueryCache(
            @Value("${cache.stats-query.ttl-seconds:60}") int ttlSeconds,
            @Value("${cache.stats-query.max-size:5000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    /**
     * Read from cache.
     *
     * @param endpoint   endpoint path
     * @param paramsJson query params JSON
     * @return cached result JSON, returns  {@link Optional#empty()}
     */
    public Optional<String> get(String endpoint, String paramsJson) {
        return cache.get(buildKey(endpoint, paramsJson));
    }

    /**
     * Write to cache.
     *
     * @param endpoint   endpoint path
     * @param paramsJson query params JSON
     * @param jsonResult cache result JSON
     */
    public void put(String endpoint, String paramsJson, String jsonResult) {
        cache.put(buildKey(endpoint, paramsJson), jsonResult);
    }

    /**
     * Clean up expired entries.
     *
     * @return number of cleaned entries
     */
    public int cleanupExpired() {
        return cache.cleanupExpired();
    }

    private String buildKey(String endpoint, String paramsJson) {
        String raw = endpoint + ":" + paramsJson;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            log.warn("SHA-256 not available, using raw key as fallback", e);
            return raw;
        }
    }
}
