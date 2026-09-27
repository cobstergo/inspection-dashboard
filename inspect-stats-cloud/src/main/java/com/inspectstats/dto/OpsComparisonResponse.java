package com.inspectstats.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 页签二「运营对比分析」响应：本期 / 上期 / 变化 / 环比 / 说明。
 *
 * <p>数据源为 {@code op_report} 表，取最近两个统计期间。</p>
 *
 * <p><b>DTO 是 JSON 的出口，因此字段一律用可空类型，而不是 {@code Optional}</b>：
 * Jackson 会把 {@code Optional} 序列化成 {@code {"present":false}} 这样的对象，
 * 破坏前端契约。服务层全程用 {@code Optional} 推导，只在这里用
 * {@code orElse(null)} 落地成 {@code null} —— 由前端渲染成 {@code -}。
 * 空值约定详见 {@code com.inspectstats.common.Texts} 的类注释。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpsComparisonResponse {

    /** 本期统计期间，如 2026-Q3 */
    @JsonProperty("current_period")
    private String currentPeriod;

    /** 上期统计期间，如 2026-Q2 */
    @JsonProperty("previous_period")
    private String previousPeriod;

    /** 期间环比明细 */
    private List<Metric> metrics;

    /** 单项运营指标的期间对比。
     *
     * <p>数值字段用包装类型：{@code op_report} 里 {@code target_user_count}、
     * {@code coverage_rate} 无法从提交记录推出（前者是业务目标，后者需要前者作分母），
     * **库里可能就是 NULL**。这里如实返回 null，
     * 不做「NULL → 0」的转换 —— 0 是「真的是 0」，null 才是「未知」，前端据此显示 “-”。</p>
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Metric {

        /** 指标键，供前端定位 */
        private String key;

        /** 指标名称，如「覆盖率」 */
        private String name;

        /** 本期值；未知为 null */
        private Double current;

        /** 上期值；无上期或未知为 null */
        private Double previous;

        /** 变化量（本期 - 上期）；任一期未知为 null */
        private Double change;

        /** 环比（%）；上期未知或为 0 时为 null */
        @JsonProperty("change_pct")
        private Double changePct;

        /** 是否上升；变化量未知时为 null */
        @JsonProperty("is_up")
        private Boolean isUp;

        /** 单位：''、'%'、'次/人/周' */
        private String unit;

        /** 说明文案 */
        private String note;
    }
}
