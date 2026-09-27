package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 页签二「运营对比分析」响应：本期 / 上期 / 变化 / 环比 / 说明。
 *
 * <p>数据源为 {@code op_report} 表，取最近两个统计期间。</p>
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
     * {@code coverage_rate}、{@code cumulative_feedback}、{@code closure_rate}
     * 无法从提交记录推出，**库里就是 NULL**。这里如实返回 null，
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
