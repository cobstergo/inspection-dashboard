package com.inspectstats.config;

import com.inspectstats.cache.AuthCache;
import com.inspectstats.cache.IdempotencyCache;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.cache.TypeDictCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 缓存后台清理任务配置。
 *
 * <p>每 5 分钟定时清理各缓存中的过期条目，防止内存膨胀。</p>
 */
@Configuration
public class CacheConfig {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    private final AuthCache authCache;
    private final IdempotencyCache idempotencyCache;
    private final TypeDictCache typeDictCache;
    private final StatsQueryCache statsQueryCache;

    public CacheConfig(AuthCache authCache, IdempotencyCache idempotencyCache,
                       TypeDictCache typeDictCache, StatsQueryCache statsQueryCache) {
        this.authCache = authCache;
        this.idempotencyCache = idempotencyCache;
        this.typeDictCache = typeDictCache;
        this.statsQueryCache = statsQueryCache;
    }

    /**
     * 后台定时清理过期缓存条目（每 5 分钟）。
     */
    @Scheduled(fixedRate = 300_000)
    public void cleanupExpiredCaches() {
        int auth = authCache.cleanupExpired();
        int idemp = idempotencyCache.cleanupExpired();
        int stats = statsQueryCache.cleanupExpired();

        if (auth > 0 || idemp > 0 || stats > 0) {
            log.info("缓存清理完成: auth={}, idempotency={}, stats={}", auth, idemp, stats);
        }
    }

    /**
     * 定时刷新巡检类型字典缓存（每 10 分钟）。
     */
    @Scheduled(fixedRate = 600_000)
    public void refreshTypeDictCache() {
        typeDictCache.refresh();
        log.debug("巡检类型字典缓存已刷新");
    }
}
