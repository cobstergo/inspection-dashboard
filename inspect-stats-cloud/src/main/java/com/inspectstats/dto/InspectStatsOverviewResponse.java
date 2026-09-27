package com.inspectstats.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 页签一「巡检项统计」聚合响应：KPI 卡片 + 7 张图表的数据集。
 *
 * <p>字段映射口径见 docs/巡检统计运营看板设计文档.md 第 4 章。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectStatsOverviewResponse {

    /** KPI 卡片 */
    private Kpi kpi;

    /** 各产品领域巡检项数量（环形图 / 纵向柱状图共用） */
    @JsonProperty("product_types")
    private List<NameValue> productTypes;

    /** 各部门巡检项数量（横向条形 Top8） */
    private List<NameValue> departments;

    /** 所属模块统计（横向条形） */
    private List<NameValue> modules;

    /** 对应巡检项版本（横向条形） */
    private List<NameValue> versions;

    /** 每日巡检项更新数量（面积图，含上期对比） */
    private DailySeries daily;

    /** 季度巡检项统计（柱状 + 趋势线） */
    private List<QuarterPoint> quarters;

    /** KPI 卡片数据。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Kpi {

        @JsonProperty("total_items")
        private long totalItems;

        @JsonProperty("active_items")
        private long activeItems;

        /** 活跃占比（%），保留一位小数 */
        @JsonProperty("active_rate")
        private double activeRate;

        @JsonProperty("product_type_count")
        private long productTypeCount;

        @JsonProperty("department_count")
        private long departmentCount;

        @JsonProperty("total_code_lines")
        private long totalCodeLines;

        @JsonProperty("avg_code_lines")
        private long avgCodeLines;
    }

    /** 通用「名称 + 数量」二元组。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NameValue {

        private String name;

        private long value;
    }

    /** 每日更新曲线的一个点。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyPoint {

        /** yyyy-MM-dd */
        private String date;

        /** MM-dd，供坐标轴展示 */
        private String label;

        private long count;
    }

    /** 每日更新序列：本期与等长上期，用于环比对比。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailySeries {

        @JsonProperty("range_days")
        private int rangeDays;

        private List<DailyPoint> current;

        private List<DailyPoint> previous;
    }

    /** 季度统计的一个点。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuarterPoint {

        /** 形如 2026Q3 */
        private String quarter;

        /** 该季度新增巡检项数 */
        private long added;

        /** 该季度有更新的巡检项数（去重） */
        @JsonProperty("active_count")
        private long activeCount;
    }
}
