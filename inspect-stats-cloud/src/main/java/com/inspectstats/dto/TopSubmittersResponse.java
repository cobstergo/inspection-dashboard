package com.inspectstats.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 提交人排行：当前周期（周 / 月 / 季）内提交量最高的提交人。
 *
 * <p>对应 demo「巡检项统计」页签的「提交人排行」卡片。周期口径为自然周（周一起）、
 * 自然月、自然季，区间为「周期起点 ~ 今天」。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopSubmittersResponse {

    /** 统计维度：week / month / quarter */
    private String dimension;

    /** 周期起始日期 yyyy-MM-dd */
    @JsonProperty("start_date")
    private String startDate;

    /** 周期结束日期 yyyy-MM-dd（即今天） */
    @JsonProperty("end_date")
    private String endDate;

    /** 周期内提交总次数，用于计算占比 */
    @JsonProperty("total_count")
    private long totalCount;

    /** 按提交量降序的提交人列表 */
    private List<Submitter> submitters;

    /** 单个提交人的提交量。 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Submitter {

        /** 提交人工号 */
        @JsonProperty("emp_no")
        private String empNo;

        /** 提交人姓名；员工表无记录时回退为工号 */
        @JsonProperty("emp_name")
        private String empName;

        /** 提交人所属部门名称，未维护部门时为 null */
        @JsonProperty("dept_name")
        private String deptName;

        /** 周期内提交次数 */
        private long count;

        /** 占周期内提交总量的比例（%） */
        private double share;
    }
}
