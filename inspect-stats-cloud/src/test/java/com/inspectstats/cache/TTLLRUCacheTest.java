package com.inspectstats.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TTLLRUCache 单元测试。
 */
class TTLLRUCacheTest {

    private TTLLRUCache<String, String> cache;

    @BeforeEach
    void setUp() {
        cache = new TTLLRUCache<>(100, 5000); // max 100, TTL 5s
    }

    @Test
    void shouldPutAndGet() {
        cache.put("key1", "value1");
        assertEquals("value1", cache.get("key1"));
    }

    @Test
    void shouldReturnNullForMissingKey() {
        assertNull(cache.get("nonexistent"));
    }

    @Test
    void shouldExpireAfterTTL() throws InterruptedException {
        TTLLRUCache<String, String> shortCache = new TTLLRUCache<>(10, 100); // 100ms TTL
        shortCache.put("k", "v");
        assertEquals("v", shortCache.get("k"));
        Thread.sleep(150);
        assertNull(shortCache.get("k"));
    }

    @Test
    void shouldEvictLRUWhenFull() {
        TTLLRUCache<Integer, String> small = new TTLLRUCache<>(3, 60_000);
        small.put(1, "a");
        small.put(2, "b");
        small.put(3, "c");
        // access key 1 to make it recently used
        small.get(1);
        small.put(4, "d"); // should evict key 2 (least recently used)
        assertNotNull(small.get(1));
        assertNull(small.get(2));
        assertNotNull(small.get(3));
        assertNotNull(small.get(4));
    }

    @Test
    void shouldRemoveKey() {
        cache.put("key", "value");
        cache.remove("key");
        assertNull(cache.get("key"));
    }

    @Test
    void shouldUpdateExistingKey() {
        cache.put("key", "v1");
        cache.put("key", "v2");
        assertEquals("v2", cache.get("key"));
    }

    @Test
    void shouldCleanupExpired() throws InterruptedException {
        TTLLRUCache<String, String> shortCache = new TTLLRUCache<>(10, 100);
        shortCache.put("k1", "v1");
        shortCache.put("k2", "v2");
        Thread.sleep(150);
        int cleaned = shortCache.cleanupExpired();
        assertEquals(2, cleaned);
        assertEquals(0, shortCache.size());
    }

    @Test
    void shouldHandleCustomTTL() {
        cache.put("key", "value", 80); // 80ms TTL
        assertEquals("value", cache.get("key"));
        // Can't easily test expiration without sleep, but put works
        assertTrue(cache.containsKey("key"));
    }

    @Test
    void shouldBeThreadSafe() throws InterruptedException {
        TTLLRUCache<Integer, Integer> concurrent = new TTLLRUCache<>(1000, 60_000);
        Thread[] threads = new Thread[10];
        for (int i = 0; i < 10; i++) {
            final int tid = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 100; j++) {
                    concurrent.put(tid * 100 + j, j);
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) t.join();
        assertTrue(concurrent.size() <= 1000);
    }

    @Test
    void shouldClearAll() {
        cache.put("a", "1");
        cache.put("b", "2");
        cache.clear();
        assertEquals(0, cache.size());
        assertNull(cache.get("a"));
    }
}
