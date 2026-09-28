package com.inspectstats.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link RowValues} 的取值语义测试。
 *
 * <p>它是「行取值」的唯一入口，四组取法各有明确用途，混用会静默出错：
 * 用 {@code longOrZero} 取运营指标会把「未知」显示成 0；用 {@code optDouble}
 * 取聚合计数又会让本该是 0 的地方变成 null。这里把边界钉住。</p>
 */
class RowValuesTest {
    /** SQLite 风格的数值行 */
    private static Map<String, Object> sqliteRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("cnt", 7); // Integer
        row.put("rate", 70.0); // Double
        row.put("name", "INS-WL-0012");
        row.put("empty", null);
        return row;
    }

    /** PostgreSQL 风格的数值行：COUNT 返回 BigInteger、NUMERIC 返回 BigDecimal */
    private static Map<String, Object> postgresRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("cnt", BigInteger.valueOf(7));
        row.put("rate", new java.math.BigDecimal("70.0"));
        return row;
    }

    @Test
    @DisplayName("两种数据库的数值类型都能取：Integer/BigInteger、Double/BigDecimal")
    void shouldReadBothDatabaseTypes() {
        assertEquals(7, RowValues.optInt(sqliteRow(), "cnt").getAsInt());
        assertEquals(7, RowValues.optInt(postgresRow(), "cnt").getAsInt());
        assertEquals(70.0, RowValues.optDouble(sqliteRow(), "rate").getAsDouble(), 1e-9);
        assertEquals(70.0, RowValues.optDouble(postgresRow(), "rate").getAsDouble(), 1e-9);
    }

    @Test
    @DisplayName("「缺失」与「真的是 0」必须区分：0 有值，null 没有")
    void shouldDistinguishMissingFromZero() {
        Map<String, Object> row = new HashMap<>();
        row.put("zero", 0);
        row.put("missing", null);

        assertTrue(RowValues.optInt(row, "zero").isPresent(), "0 是有效值，不能当成缺失");
        assertEquals(0, RowValues.optInt(row, "zero").getAsInt());
        assertTrue(RowValues.optInt(row, "missing").isEmpty());
        assertTrue(RowValues.optInt(row, "not_a_column").isEmpty());
        assertTrue(RowValues.optInt(null, "zero").isEmpty(), "整行为 null 也要安全");
    }

    @Test
    @DisplayName("DTO 边界：intOrNull/doubleOrNull 把缺失装箱成 null")
    void shouldBoxForDtoBoundary() {
        Map<String, Object> row = new HashMap<>();
        row.put("is_push", 1);
        row.put("cost", 2.5);

        assertEquals(Integer.valueOf(1), RowValues.intOrNull(row, "is_push"));
        assertEquals(Double.valueOf(2.5), RowValues.doubleOrNull(row, "cost"));
        assertNull(RowValues.intOrNull(row, "nope"));
        assertNull(RowValues.doubleOrNull(row, "nope"));
        assertNull(RowValues.intOrNull(null, "is_push"));
    }

    @Test
    @DisplayName("聚合计数：缺失即 0，且非数值不会抛异常")
    void shouldTreatMissingCountAsZero() {
        Map<String, Object> row = new HashMap<>();
        row.put("cnt", BigInteger.valueOf(9));
        row.put("label", "不是数字");

        assertEquals(9L, RowValues.longOrZero(row, "cnt"));
        assertEquals(0L, RowValues.longOrZero(row, "missing"));
        assertEquals(0L, RowValues.longOrZero(row, "label"), "类型不对时按缺失处理，不抛类型转换异常");
        assertEquals(0L, RowValues.longOrZero(null, "cnt"));
    }

    @Test
    @DisplayName("文本列：非字符串也能转成字符串，缺失为 empty")
    void shouldReadText() {
        assertEquals("INS-WL-0012", RowValues.optStr(sqliteRow(), "name").orElseThrow());
        assertEquals("7", RowValues.optStr(sqliteRow(), "cnt").orElseThrow(), "数值列也能读成文本");
        assertTrue(RowValues.optStr(sqliteRow(), "empty").isEmpty(), "列值为 null 时是缺失而不是空串");
        assertTrue(RowValues.opt(null, "name").isEmpty());
    }
}
