package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 幂等去重缓存，基于 X-Request-ID 去重。
 *
 * <p>缓存已处理请求的 ID，防止网络重试导致重复统计。</p>
 * <ul>
 *   <li>缓存键：X-Request-ID 的 SHA-256 哈希（节省内存）</li>
 *   <li>缓存值：track_id（云端追踪ID）</li>
 *   <li>TTL：24 小时</li>
 *   <li>最大容量：500,000 条</li>
 * </ul>
 *
 * <p>内存估算：500,000 × ~120B ≈ 60 MB</p>
 */
@Component
/**
 * 进程内缓存。
 */
public class IdempotencyCache {

    private final TTLLRUCache<String, String> cache;

    public IdempotencyCache(
            @Value("${cache.idempotency.ttl-seconds:86400}") int ttlSeconds,
            @Value("${cache.idempotency.max-size:500000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    /**
     * 检查请求是否已处理过。
     *
     * @param requestId 原始 X-Request-ID
     * @param trackId   云端追踪 ID
     * @return 如果是重复请求返回已有的 trackId，否则返回 {@link Optional#empty()}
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
     * 仅检查（不记录）。
     */
    /**
     * isDuplicate 操作。
     */
    public boolean isDuplicate(String requestId) {
        return cache.containsKey(sha256(requestId));
    }

    /**
     * 清理过期条目。
     *
     * @return 清理的条目数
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
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
