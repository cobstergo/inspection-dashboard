package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 统计查询结果缓存（可选增强）。
 *
 * <p>缓存统计查询接口的响应，降低 DB 聚合压力。</p>
 * <ul>
 *   <li>缓存键：查询接口路径 + 参数哈希</li>
 *   <li>TTL：1 分钟</li>
 *   <li>最大容量：5,000 条</li>
 * </ul>
 *
 * <p>注意：仅缓存 GET 类统计查询接口。</p>
 */
@Component
public class StatsQueryCache {

    private final TTLLRUCache<String, String> cache;

    public StatsQueryCache(
            @Value("${cache.stats-query.ttl-seconds:60}") int ttlSeconds,
            @Value("${cache.stats-query.max-size:5000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    public String get(String endpoint, String paramsJson) {
        return cache.get(buildKey(endpoint, paramsJson));
    }

    public void put(String endpoint, String paramsJson, String jsonResult) {
        cache.put(buildKey(endpoint, paramsJson), jsonResult);
    }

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
            return raw;
        }
    }
}
