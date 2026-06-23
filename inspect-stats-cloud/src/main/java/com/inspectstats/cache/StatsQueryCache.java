package com.inspectstats.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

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
/**
 * 进程内缓存。
 */
public class StatsQueryCache {

    private final TTLLRUCache<String, String> cache;

    public StatsQueryCache(
            @Value("${cache.stats-query.ttl-seconds:60}") int ttlSeconds,
            @Value("${cache.stats-query.max-size:5000}") int maxSize) {
        this.cache = new TTLLRUCache<>(maxSize, ttlSeconds * 1000L);
    }

    /**
     * 从缓存读取。
     *
     * @param endpoint   接口路径
     * @param paramsJson 查询参数 JSON
     * @return 缓存的结果 JSON，未命中返回 {@link Optional#empty()}
     */
    public Optional<String> get(String endpoint, String paramsJson) {
        return cache.get(buildKey(endpoint, paramsJson));
    }

    /**
     * 存入缓存。
     *
     * @param endpoint   接口路径
     * @param paramsJson 查询参数 JSON
     * @param jsonResult 缓存结果 JSON
     */
    public void put(String endpoint, String paramsJson, String jsonResult) {
        cache.put(buildKey(endpoint, paramsJson), jsonResult);
    }

    /**
     * 清理过期条目。
     *
     * @return 清理的条目数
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
            return raw;
        }
    }
}
