package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * Operations comparison report Mapper (MyBatis, annotation SQL only).
 *
 * <p>Backs 页签二「运营对比分析」. Periods are stored as {@code YYYY-QN}, so a plain
 * string sort yields reverse-chronological order in both SQLite and PostgreSQL.</p>
 *
 * <p>除读取外，本 Mapper 还提供 <b>按提交记录自动统计</b> 所需的聚合与写入语句，
 * 由 {@code OpsReportService} 调用。</p>
 */
@Mapper
public interface OpReportMapper {

    /**
     * All operation reports, newest period first.
     *
     * @return rows of stat_period and the seven operation metrics
     */
    @Select("SELECT stat_period, target_user_count, covered_user_count, coverage_rate, " +
            "week_active_count, usage_freq, cumulative_feedback, closure_rate " +
            "FROM op_report " +
            "ORDER BY stat_period DESC")
    List<Map<String, Object>> findAllNewestFirst();

    /**
     * 区间内去重后的提交人数 —— 「覆盖人数」与「周活跃」都用它统计。
     *
     * @param start 区间下界（yyyy-MM-dd HH:mm:ss，闭区间）
     * @param end   区间上界（yyyy-MM-dd HH:mm:ss，开区间）
     * @return 去重后的 emp_no 数量
     */
    @Select("SELECT COUNT(DISTINCT emp_no) FROM insp_submit_record " +
            "WHERE submit_time >= #{start} AND submit_time < #{end}")
    int countDistinctUsers(@Param("start") String start, @Param("end") String end);

    /**
     * 区间内的提交总次数，用于折算「使用频次」。
     *
     * @param start 区间下界（闭区间）
     * @param end   区间上界（开区间）
     * @return 提交记录条数
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record " +
            "WHERE submit_time >= #{start} AND submit_time < #{end}")
    int countSubmits(@Param("start") String start, @Param("end") String end);

    /**
     * 提交记录总数，用于判断是否值得生成报告。
     *
     * @return insp_submit_record 行数
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record")
    int countSubmitRecords();

    /**
     * 按统计期间 UPSERT 一条运营报告。
     *
     * <p><b>只写能从提交记录算出来的四个指标</b>，另外三个（{@code target_user_count}、
     * {@code cumulative_feedback}、{@code closure_rate}）不在语句里出现：</p>
     * <ul>
     *   <li>插入时它们保持 NULL（前两者需要业务目标，后者需要反馈系统数据，提交记录里没有）</li>
     *   <li>更新时**不会被覆盖** —— 人工或外部导入填过的值得以保留</li>
     * </ul>
     *
     * @param statPeriod      统计期间，形如 2026-Q3
     * @param coveredUserCount 区间内去重提交人数（NOT NULL 列，必填）
     * @param weekActiveCount  近 7 天去重活跃人数
     * @param usageFreq        使用频次（次/人/周），周活跃为 0 时传 null
     * @param createdTime      本次统计时间（yyyy-MM-dd HH:mm:ss）
     * @return 受影响行数
     */
    @Insert("INSERT INTO op_report (stat_period, covered_user_count, week_active_count, usage_freq, created_time) " +
            "VALUES (#{statPeriod}, #{coveredUserCount}, #{weekActiveCount}, #{usageFreq}, #{createdTime}) " +
            "ON CONFLICT (stat_period) DO UPDATE SET " +
            "covered_user_count = excluded.covered_user_count, " +
            "week_active_count  = excluded.week_active_count, " +
            "usage_freq         = excluded.usage_freq, " +
            "created_time       = excluded.created_time")
    int upsertComputed(@Param("statPeriod") String statPeriod,
                       @Param("coveredUserCount") int coveredUserCount,
                       @Param("weekActiveCount") int weekActiveCount,
                       @Param("usageFreq") Double usageFreq,
                       @Param("createdTime") String createdTime);
}
