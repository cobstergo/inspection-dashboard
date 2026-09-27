package com.inspectstats.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link InspectIngestService} 结果对象的不可变性测试。
 *
 * <p>这些结果对象会直接交给控制器序列化成响应，因此「构造之后不能再被外部改动」
 * 是明确契约 —— 一旦破坏，会出现「响应体与日志不一致」这类很难排查的问题。</p>
 */
class InspectIngestServiceTest {

    @Test
    @DisplayName("BatchResult 会对失败明细做防御性拷贝：外部改原列表不影响结果")
    void batchResultShouldBeImmutable() {
        List<Map<String, Object>> source = new ArrayList<>();
        source.add(Map.of("inspect_id", "INS-WL-0012", "reason", "boom"));

        InspectIngestService.BatchResult result = new InspectIngestService.BatchResult(2, 1, 1, source);

        // 构造之后再改原列表：结果对象必须不受影响
        source.add(Map.of("inspect_id", "INS-WL-0013", "reason", "late"));

        assertEquals(1, result.failures().size());
        assertEquals(1, result.failed());
        assertEquals("INS-WL-0012", result.failures().get(0).get("inspect_id"));
    }

    @Test
    @DisplayName("BatchResult 暴露的失败明细是只读列表：调用方改不动")
    void batchResultFailuresShouldBeReadOnly() {
        InspectIngestService.BatchResult result =
                new InspectIngestService.BatchResult(1, 0, 1, List.of(Map.of("inspect_id", "X")));

        assertThrows(
                UnsupportedOperationException.class, () -> result.failures().add(Map.of("inspect_id", "Y")));
    }
}
