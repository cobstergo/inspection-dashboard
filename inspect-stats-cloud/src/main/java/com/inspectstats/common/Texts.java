package com.inspectstats.common;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * 文本归一化助手：把「没有值」统一表达为 {@link Optional#empty()}。
 *
 * <p>本项目的入参大量来自 HTTP 查询串与上报报文，因此「缺失」有两种形态：
 * {@code null} 与空白串（{@code ""} / {@code "   "}）。散落各处的
 * {@code x == null || x.isBlank()} 既重复又容易漏写，这里统一收口。</p>
 *
 * <p><b>为什么返回值是 {@code String} 而不是 {@code Optional<String>} 的场合仍然存在</b>：
 * MyBatis 的 {@code #{param}} 与 {@code <if test="param != null">} 都不认识
 * {@code Optional}，JSON 序列化也不认识（会变成 {@code {"present":false}}），
 * 因此跨这两道边界时必须显式 {@link #trimmedOrNull(String)} 落回 {@code null}。
 * 这样写出来的是**有意的空值**，而不是顺手漏掉的判空。</p>
 */
public final class Texts {

    private Texts() {
    }

    /**
     * 去掉首尾空白；{@code null} 或全空白都视为「没有值」。
     *
     * @param value 原始文本，可为 null
     * @return 归一化后的文本；没有值时返回 {@link Optional#empty()}
     */
    public static Optional<String> trimmed(String value) {
        return Optional.ofNullable(value)
                .map(String::trim)
                .filter(trimmed -> !trimmed.isEmpty());
    }

    /**
     * 去掉首尾空白，没有值时给出 {@code null}。
     *
     * <p>用于必须落回 {@code null} 的边界：MyBatis 参数、JSON 字段、
     * 以及「未知」与「默认值」需要区分的场景。</p>
     *
     * @param value 原始文本，可为 null
     * @return 归一化后的文本；没有值时返回 null
     */
    public static String trimmedOrNull(String value) {
        return trimmed(value).orElse(null);
    }

    /**
     * 按优先级返回第一个非空白文本。
     *
     * <p>典型用途是「回退链」：主名称 → 备用名称 → 兜底值，
     * 例如占位巡检项的名称取 {@code target_friendly_name} → {@code target} → {@code itemId}。</p>
     *
     * @param values 候选值，按优先级排列，可为 null 或空白
     * @return 首个非空白值；全部没有值时返回 {@link Optional#empty()}
     */
    public static Optional<String> firstNonBlank(String... values) {
        return Optional.ofNullable(values)
                .stream()
                .flatMap(Arrays::stream)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(trimmed -> !trimmed.isEmpty())
                .findFirst();
    }
}
