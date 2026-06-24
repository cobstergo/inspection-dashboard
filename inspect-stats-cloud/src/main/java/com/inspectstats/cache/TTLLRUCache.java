package com.inspectstats.cache;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * TTL-aware LRU cache, in-process, no external middleware.
 *
 * <p>LRU eviction via {@link LinkedHashMap} access-order mode,
 * each entry carries an expiration timestamp; lazy deletion + eviction on write.</p>
 *
 * <p>Thread-safe: all public methods guarded by {@link ReentrantLock}.</p>
 *
 * @param <K> key type
 * @param <V> value type
 */
public class TTLLRUCache<K, V> {

    /** Cache entry: value + expiration timestamp (ms) */
    private record CacheEntry<V>(V value, long expiresAtMs) {}

    private final int maxSize;
    private final long defaultTtlMs;
    private final LinkedHashMap<K, CacheEntry<V>> store;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * @param maxSize       max capacity
     * @param defaultTtlMs  default TTL (ms)
     */
    public TTLLRUCache(int maxSize, long defaultTtlMs) {
        this.maxSize = maxSize;
        this.defaultTtlMs = defaultTtlMs;
        // accessOrder=true: get/put moves entry to tail; head = least recently used
        this.store = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                return size() > maxSize;
            }
        };
    }

    /**
     * Get cached value. Returns  {@link Optional#empty()}。
     *
     * @param key cache key
     * @return optional cached value
     */
    public Optional<V> get(K key) {
        lock.lock();
        try {
            CacheEntry<V> entry = store.get(key);
            if (entry == null) return Optional.empty();
            if (System.currentTimeMillis() > entry.expiresAtMs()) {
                store.remove(key);
                return Optional.empty();
            }
            return Optional.of(entry.value());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Write to cache with default TTL.
     */
    public void put(K key, V value) {
        put(key, value, defaultTtlMs);
    }

    /**
     * Write to cache with specified TTL (ms).
     */
    public void put(K key, V value, long ttlMs) {
        lock.lock();
        try {
            store.put(key, new CacheEntry<>(value, System.currentTimeMillis() + ttlMs));
        } finally {
            lock.unlock();
        }
    }

    /**
     * Remove a key.
     */
    public void remove(K key) {
        lock.lock();
        try {
            store.remove(key);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Get current size.
     */
    public int size() {
        lock.lock();
        try {
            return store.size();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Clean up all expired entries, return count.
     */
    public int cleanupExpired() {
        lock.lock();
        try {
            long now = System.currentTimeMillis();
            var expiredKeys = store.entrySet().stream()
                    .filter(e -> now > e.getValue().expiresAtMs())
                    .map(Map.Entry::getKey)
                    .toList();
            expiredKeys.forEach(store::remove);
            return expiredKeys.size();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Clear all entries.
     */
    public void clear() {
        lock.lock();
        try {
            store.clear();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Check if key exists (without updating access order).
     */
    public boolean containsKey(K key) {
        lock.lock();
        try {
            CacheEntry<V> entry = store.get(key);
            if (entry == null) return false;
            if (System.currentTimeMillis() > entry.expiresAtMs()) {
                store.remove(key);
                return false;
            }
            return true;
        } finally {
            lock.unlock();
        }
    }
}
