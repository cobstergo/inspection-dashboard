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

    /** 单项运营指标的期间对比。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Metric {

        /** 指标键，供前端定位 */
        private String key;

        /** 指标名称，如「覆盖率」 */
        private String name;

        /** 本期值 */
        private double current;

        /** 上期值 */
        private double previous;

        /** 变化量（本期 - 上期） */
        private double change;

        /** 环比（%），上期为 0 时记 0 */
        @JsonProperty("change_pct")
        private double changePct;

        /** 是否上升 */
        @JsonProperty("is_up")
        private boolean isUp;

        /** 单位：''、'%'、'次/人/周' */
        private String unit;

        /** 说明文案 */
        private String note;
    }
}
