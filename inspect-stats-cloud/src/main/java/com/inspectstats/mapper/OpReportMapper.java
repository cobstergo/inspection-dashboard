package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * Operations comparison report Mapper (MyBatis, annotation SQL only).
 *
 * <p>Backs 页签二「运营对比分析」. Periods are stored as {@code YYYY-QN}, so a plain
 * string sort yields reverse-chronological order in both SQLite and PostgreSQL.</p>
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
}
