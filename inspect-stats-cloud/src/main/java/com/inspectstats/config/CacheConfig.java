package com.inspectstats.config;

import com.inspectstats.cache.IdempotencyCache;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.cache.TypeDictCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 缓存后台清理任务配置。
 */
@Configuration
public class CacheConfig {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    private final IdempotencyCache idempotencyCache;
    private final TypeDictCache typeDictCache;
    private final StatsQueryCache statsQueryCache;

    public CacheConfig(IdempotencyCache idempotencyCache,
                       TypeDictCache typeDictCache, StatsQueryCache statsQueryCache) {
        this.idempotencyCache = idempotencyCache;
        this.typeDictCache = typeDictCache;
        this.statsQueryCache = statsQueryCache;
    }

    @Scheduled(fixedRate = 300_000)
    /**
     * 定时清理所有缓存中的过期条目。
     */
    public void cleanupExpiredCaches() {
        int idemp = idempotencyCache.cleanupExpired();
        int stats = statsQueryCache.cleanupExpired();
        if (idemp > 0 || stats > 0) {
            log.info("Cache cleanup done: idempotency={}, stats={}", idemp, stats);
        }
    }

    @Scheduled(fixedRate = 600_000)
    /**
     * 定时刷新巡检类型字典缓存。
     */
    public void refreshTypeDictCache() {
    /**
     * 定时刷新巡检类型字典缓存。
     */
        typeDictCache.refresh();
        log.debug("Type dict cache refreshed");
    }
}
