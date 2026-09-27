package com.inspectstats.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link Texts} 与 {@link DateRanges} 的空值约定测试。
 *
 * <p>这两处是「缺失」的收口点：{@code null} 与空白串都必须折叠成
 * {@link Optional#empty()}，需要落回 {@code null} 的边界再显式转换，
 * 否则 MyBatis 的 {@code <if test="x != null">} 会漏掉 {@code "  "} 这种入参。</p>
 */
class TextsTest {

    @Test
    @DisplayName("trimmed：null / 空串 / 全空白都视为「没有值」，其余去首尾空白")
    void shouldNormalizeBlankToEmpty() {
        assertTrue(Texts.trimmed(null).isEmpty());
        assertTrue(Texts.trimmed("").isEmpty());
        assertTrue(Texts.trimmed("   ").isEmpty());
        assertEquals("分布式", Texts.trimmed("  分布式  ").orElseThrow());
    }

    @Test
    @DisplayName("trimmedOrNull：给 MyBatis 参数用时落回 null")
    void shouldFallBackToNull() {
        assertNull(Texts.trimmedOrNull(null));
        assertNull(Texts.trimmedOrNull("  "));
        assertEquals("INS-WL-0012", Texts.trimmedOrNull(" INS-WL-0012 "));
    }

    @Test
    @DisplayName("firstNonBlank：按优先级回退，全部为空时没有值")
    void shouldPickFirstNonBlank() {
        assertEquals("可读名称", Texts.firstNonBlank(null, "  ", "可读名称", "备用").orElseThrow());
        assertTrue(Texts.firstNonBlank(null, " ", "").isEmpty());
        assertTrue(Texts.firstNonBlank((String[]) null).isEmpty());
        assertTrue(Texts.firstNonBlank().isEmpty());
    }

    @Test
    @DisplayName("DateRanges.validate：不传日期合法，传了就必须是 yyyy-MM-dd")
    void shouldValidateDate() {
        DateRanges.validate(null);
        DateRanges.validate("");
        DateRanges.validate("  ");
        DateRanges.validate("2026-09-27");

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> DateRanges.validate("2026/09/27"));
        assertTrue(error.getMessage().contains("2026/09/27"), error.getMessage());
    }

    @Test
    @DisplayName("DateRanges：日期缺省时走默认区间，右开区间上界为次日 00:00:00")
    void shouldDefaultBounds() {
        LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
        DateTimeFormatter ts = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        assertEquals(todayUtc.minusDays(14).atStartOfDay().format(ts), DateRanges.startBound(null, 14));
        assertEquals("2026-09-28 00:00:00", DateRanges.endBound("2026-09-27"));
        assertEquals("2026-09-27 00:00:00", DateRanges.startBound("2026-09-27", 14));

        // 不传结束日期时默认到明天，保证「今天」的数据也在区间内
        assertEquals(todayUtc.plusDays(1).atStartOfDay().format(ts), DateRanges.endBound(null));
        assertEquals(todayUtc.format(DateTimeFormatter.ISO_LOCAL_DATE), DateRanges.format(DateRanges.todayUtc()));
    }

    @Test
    @DisplayName("DateRanges.parseIso8601：带偏移量的一律换算到 UTC，不带偏移量的按 UTC 解释")
    void shouldParseIso8601() {
        // 北京时间 18:30 就是 UTC 10:30 —— 落库必须是 10:30，
        // 否则现场（UTC）与服务端（本地）写进同一列的时间会差若干小时
        assertEquals(LocalDateTime.of(2026, 6, 9, 10, 30), DateRanges.parseIso8601("2026-06-09T18:30:00+08:00"));
        assertEquals(LocalDateTime.of(2026, 6, 9, 10, 30), DateRanges.parseIso8601("2026-06-09T10:30:00Z"));
        // 没有偏移量时按 UTC 解释，而不是按服务端所在时区
        assertEquals(LocalDateTime.of(2026, 6, 9, 18, 30), DateRanges.parseIso8601("2026-06-09T18:30:00"));

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime fallback = DateRanges.parseIso8601("不是时间");
        assertTrue(!fallback.isBefore(before), "无法解析时应退化为当前 UTC 时间");
        assertTrue(!DateRanges.parseIso8601((String) null).isBefore(before));
    }

    @Test
    @DisplayName("DateRanges.nowTimestamp：服务端自己产生的时间同样是 UTC")
    void shouldProduceUtcNow() {
        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime parsed =
                LocalDateTime.parse(DateRanges.nowTimestamp(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        assertFalse(parsed.isBefore(before.minusSeconds(5)), "落库时间不应早于调用前的 UTC 时间");
        assertTrue(parsed.isBefore(LocalDateTime.now(ZoneOffset.UTC).plusSeconds(5)), "落库时间不应跑到未来");
    }
}
