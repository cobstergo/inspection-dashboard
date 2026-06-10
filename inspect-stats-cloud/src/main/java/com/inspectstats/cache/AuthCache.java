package com.inspectstats.cache;

import lombok.Builder;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 认证缓存，缓存客户端 Token 校验结果。
 *
 * <p>避免每次请求都查询 clients 表。</p>
 * <ul>
 *   <li>缓存维度：client_id + token_hash</li>
 *   <li>TTL：5 分钟</li>
 *   <li>最大容量：10,000 条</li>
 *   <li>淘汰策略：LRU</li>
 * </ul>
 */
@Component
public class AuthCache {

    @Data
    @Builder
    public static class AuthResult {
        private boolean valid;
        private String clientId;
        private String clientName;
        private String reason;
    }

    private final TTLLRUCache<String, AuthResult> cache;

    public AuthCache(
            @Value("${cache.auth.ttl-seconds:300}") int ttlSeconds,
            @Value("${cache.auth.max-size:10000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    /**
     * 构建缓存键：auth:{clientId}:{tokenHash}
     */
    public static String buildKey(String clientId, String tokenHash) {
        return "auth:" + clientId + ":" + tokenHash;
    }

    public AuthResult get(String clientId, String tokenHash) {
        return cache.get(buildKey(clientId, tokenHash));
    }

    public void put(String clientId, String tokenHash, AuthResult result) {
        cache.put(buildKey(clientId, tokenHash), result);
    }

    public void remove(String clientId, String tokenHash) {
        cache.remove(buildKey(clientId, tokenHash));
    }

    public int cleanupExpired() {
        return cache.cleanupExpired();
    }
}
