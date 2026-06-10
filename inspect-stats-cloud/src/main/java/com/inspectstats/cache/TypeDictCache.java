package com.inspectstats.cache;

import com.inspectstats.entity.InspectType;
import com.inspectstats.repository.InspectTypeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 巡检类型字典缓存。
 *
 * <p>缓存 inspect_types 表的全部数据，上报时校验巡检类型合法性。</p>
 * <ul>
 *   <li>缓存策略：全量加载</li>
 *   <li>TTL：10 分钟</li>
 *   <li>刷新方式：首次请求触发 + 定时全量刷新</li>
 * </ul>
 */
@Component
public class TypeDictCache {

    private final InspectTypeRepository repository;
    private final long ttlMs;
    private final ReentrantLock lock = new ReentrantLock();

    /** 类型字典：typeCode -> {displayName, category, isActive} */
    private volatile Map<String, TypeInfo> cache = new ConcurrentHashMap<>();
    private volatile long expiresAtMs = 0;

    public TypeDictCache(
            InspectTypeRepository repository,
            @Value("${cache.type-dict.ttl-seconds:600}") int ttlSeconds) {
        this.repository = repository;
        this.ttlMs = ttlSeconds * 1000L;
    }

    public record TypeInfo(String typeCode, String displayName, String category, boolean isActive) {}

    /**
     * 获取全部类型字典（自动刷新）。
     */
    public Map<String, TypeInfo> getAll() {
        // 快速路径：缓存有效直接返回
        if (System.currentTimeMillis() < expiresAtMs) {
            return cache;
        }

        // 慢速路径：加锁刷新（双重检查）
        lock.lock();
        try {
            if (System.currentTimeMillis() < expiresAtMs) {
                return cache;
            }
            refresh();
            return cache;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 校验巡检类型是否合法。
     */
    public boolean isValid(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null && info.isActive();
    }

    /**
     * 获取分类。
     */
    public String getCategory(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null ? info.category() : null;
    }

    /**
     * 主动失效（管理后台修改字典后调用）。
     */
    public void invalidate() {
        lock.lock();
        try {
            expiresAtMs = 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 全量刷新缓存。
     */
    public void refresh() {
        Map<String, TypeInfo> newCache = new ConcurrentHashMap<>();
        for (InspectType t : repository.findAll()) {
            newCache.put(t.getTypeCode(),
                    new TypeInfo(t.getTypeCode(), t.getDisplayName(),
                            t.getCategory(), t.getIsActive()));
        }
        this.cache = newCache;
        this.expiresAtMs = System.currentTimeMillis() + ttlMs;
    }
}
