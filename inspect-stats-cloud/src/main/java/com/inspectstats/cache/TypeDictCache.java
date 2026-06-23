package com.inspectstats.cache;

import com.inspectstats.entity.InspectType;
import com.inspectstats.mapper.InspectTypeMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 巡检类型字典缓存。
 */
@Component
/**
 * 进程内缓存。
 */
public class TypeDictCache {

    private final InspectTypeMapper mapper;
    private final long ttlMs;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile Map<String, TypeInfo> cache = new ConcurrentHashMap<>();
    private volatile long expiresAtMs = 0;

    public TypeDictCache(
            InspectTypeMapper mapper,
            @Value("${cache.type-dict.ttl-seconds:600}") int ttlSeconds) {
        this.mapper = mapper;
        this.ttlMs = ttlSeconds * 1000L;
    }

    /**
     * TypeInfo 操作。
     */
    public record TypeInfo(String typeCode, String displayName, String category, boolean isActive) {}

    public Map<String, TypeInfo> getAll() {
        if (System.currentTimeMillis() < expiresAtMs) {
            return cache;
        }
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
     * 校验巡检类型编码是否有效。
     *
     * @param typeCode 巡检类型编码
     * @return 是否在字典中
     */
    public boolean isValid(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null && info.isActive();
    }

    /**
     * 获取巡检类型的分类。
     *
     * @param typeCode 巡检类型编码
     * @return 分类名称，不存在时返回 null
     */
    public String getCategory(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null ? info.category() : null;
    }

    /**
     * 失效整个类型字典缓存，下次访问时重新从 DB 加载。
     */
    public void invalidate() {
        lock.lock();
        try {
            expiresAtMs = 0;
        } finally {
            lock.unlock();
        }
    }

    /** 全量刷新缓存（从 DB 加载所有类型） */
    /**
     * refresh 操作。
     */
    public void refresh() {
        Map<String, TypeInfo> newCache = new ConcurrentHashMap<>();
        for (InspectType t : mapper.findAll()) {
            newCache.put(t.getTypeCode(),
                    new TypeInfo(t.getTypeCode(), t.getDisplayName(),
                            t.getCategory(), t.getIsActive() != null && t.getIsActive()));
        }
        this.cache = newCache;
        this.expiresAtMs = System.currentTimeMillis() + ttlMs;
    }
}
