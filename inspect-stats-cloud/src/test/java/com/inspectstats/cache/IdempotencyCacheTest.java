package com.inspectstats.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * IdempotencyCache 幂等去重缓存测试。
 */
class IdempotencyCacheTest {

    private IdempotencyCache cache;

    @BeforeEach
    void setUp() {
        cache = new IdempotencyCache(86400, 1000);
    }

    @Test
    void shouldDetectDuplicate() {
        String existing = cache.checkAndRecord("req-001", "trk-001");
        assertNull(existing, "first request should pass");

        String duplicate = cache.checkAndRecord("req-001", "trk-002");
        assertEquals("trk-001", duplicate, "should return existing trackId");
    }

    @Test
    void shouldAllowUniqueRequests() {
        assertNull(cache.checkAndRecord("req-A", "trk-A"));
        assertNull(cache.checkAndRecord("req-B", "trk-B"));
        assertNull(cache.checkAndRecord("req-C", "trk-C"));
    }

    @Test
    void shouldDetectDuplicateViaIsDuplicate() {
        cache.checkAndRecord("req-x", "trk-x");
        assertTrue(cache.isDuplicate("req-x"));
        assertFalse(cache.isDuplicate("req-y"));
    }
}
