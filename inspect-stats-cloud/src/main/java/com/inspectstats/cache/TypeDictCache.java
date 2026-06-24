package com.inspectstats.cache;

import com.inspectstats.entity.InspectType;
import com.inspectstats.mapper.InspectTypeMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Inspection type dictionary cache.
 */
@Component
/**
 * In-process cache.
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
     * TypeInfo operation.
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
     * Check if inspection type code is valid.
     *
     * @param typeCode inspection type code
     * @return whether present in dictionary
     */
    public boolean isValid(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null && info.isActive();
    }

    /**
     * Get the category of an inspection type.
     *
     * @param typeCode inspection type code
     * @return category name, or null if not found
     */
    public String getCategory(String typeCode) {
        Map<String, TypeInfo> all = getAll();
        TypeInfo info = all.get(typeCode);
        return info != null ? info.category() : null;
    }

    /**
     * Invalidate the entire type dictionary cache; next access reloads from DB.
     */
    public void invalidate() {
        lock.lock();
        try {
            expiresAtMs = 0;
        } finally {
            lock.unlock();
        }
    }

    /** Full cache refresh (load all types from DB) */
    /**
     * refresh operation.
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
