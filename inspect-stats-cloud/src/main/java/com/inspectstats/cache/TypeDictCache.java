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

    public boolean isValid(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null && info.isActive();
    }

    public String getCategory(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null ? info.category() : null;
    }

    public void invalidate() {
        lock.lock();
        try {
            expiresAtMs = 0;
        } finally {
            lock.unlock();
        }
    }

    /** 全量刷新缓存（从 DB 加载所有类型） */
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
