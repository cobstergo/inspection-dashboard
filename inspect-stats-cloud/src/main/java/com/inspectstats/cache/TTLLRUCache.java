package com.inspectstats.cache;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 带 TTL 的 LRU 缓存，进程内使用，不依赖任何中间件。
 *
 * <p>使用 {@link LinkedHashMap} 的 access-order 模式实现 LRU 淘汰，
 * 每个条目携带过期时间戳，惰性删除 + 写入时淘汰。</p>
 *
 * <p>线程安全：所有公开方法使用 {@link ReentrantLock} 保护。</p>
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public class TTLLRUCache<K, V> {

    /** 缓存条目：值 + 过期时间戳(毫秒) */
    private record CacheEntry<V>(V value, long expiresAtMs) {}

    private final int maxSize;
    private final long defaultTtlMs;
    private final LinkedHashMap<K, CacheEntry<V>> store;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * @param maxSize       最大容量
     * @param defaultTtlMs  默认 TTL（毫秒）
     */
    public TTLLRUCache(int maxSize, long defaultTtlMs) {
        this.maxSize = maxSize;
        this.defaultTtlMs = defaultTtlMs;
        // accessOrder=true: get/put 时条目移到链表末尾，链表头即最久未使用
        this.store = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                return size() > maxSize;
            }
        };
    }

    /**
     * 获取缓存值。过期或不存在返回 {@link Optional#empty()}。
     *
     * @param key 缓存键
     * @return 缓存值的 Optional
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
     * 写入缓存，使用默认 TTL。
     */
    public void put(K key, V value) {
        put(key, value, defaultTtlMs);
    }

    /**
     * 写入缓存，指定 TTL（毫秒）。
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
     * 删除指定键。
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
     * 获取当前大小。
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
     * 清理所有过期条目，返回清理数量。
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
     * 清空所有条目。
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
     * 检查是否包含指定键（不更新访问顺序）。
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
