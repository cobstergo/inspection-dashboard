package com.inspectstats.mapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
     * <p>取「运营对比分析」现用的 5 个指标。原先还有 {@code cumulative_feedback}、
     * {@code closure_rate} 两列，因依赖反馈系统、恒为 NULL，已连同页面指标一起从表中删除。</p>
     *
     * @return rows of stat_period and the five operation metrics
     */
    @Select("SELECT stat_period, target_user_count, covered_user_count, coverage_rate, "
            + "week_active_count, usage_freq "
            + "FROM op_report "
            + "ORDER BY stat_period DESC")
    List<Map<String, Object>> findAllNewestFirst();

    /**
     * 区间内去重后的提交人数 —— 「覆盖人数」与「周活跃」都用它统计。
     *
     * @param start 区间下界（yyyy-MM-dd HH:mm:ss，闭区间）
     * @param end   区间上界（yyyy-MM-dd HH:mm:ss，开区间）
     * @return 去重后的 emp_no 数量
     */
    @Select("SELECT COUNT(DISTINCT emp_no) FROM insp_submit_record "
            + "WHERE submit_time >= #{start} AND submit_time < #{end}")
    int countDistinctUsers(@Param("start") String start, @Param("end") String end);

    /**
     * 区间内的提交总次数，用于折算「使用频次」。
     *
     * @param start 区间下界（闭区间）
     * @param end   区间上界（开区间）
     * @return 提交记录条数
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record " + "WHERE submit_time >= #{start} AND submit_time < #{end}")
    int countSubmits(@Param("start") String start, @Param("end") String end);

    /**
     * 提交记录总数，用于判断是否值得生成报告。
     *
     * @return insp_submit_record 行数
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record")
    int countSubmitRecords();

    /**
     * 读取该统计期间已有的目标人数。
     *
     * <p>{@code target_user_count} 是业务目标，只能由人工或外部导入提供。
     * 自动统计时先读它：有值就顺手算出覆盖率，没有就继续留空。</p>
     *
     * <p>返回 {@link Optional}：MyBatis 3.5+ 原生支持 Optional 返回类型，
     * 「该期间还没有报告行」与「报告行里目标为空」都会被折叠成
     * {@link Optional#empty()} —— 对调用方而言这两种情况本来就是一回事。</p>
     *
     * <p><b>这一处刻意保留 {@code Optional<Integer>} 而不换成 {@code OptionalInt}</b>：
     * MyBatis 只识别 {@code java.util.Optional}（{@code MapperMethod.MethodSignature}
     * 里判断的就是这个类），换成原始类型版本取不到结果。调用方
     * （{@code OpsReportService}）拿到后立即转成 {@code OptionalInt}，
     * 所以「服务内部一律用原始类型 Optional」的约定并不受影响。</p>
     *
     * @param statPeriod 统计期间，形如 2026-Q3
     * @return 目标人数；没有报告行或目标为空时返回 {@link Optional#empty()}
     */
    @Select("SELECT target_user_count FROM op_report WHERE stat_period = #{statPeriod}")
    Optional<Integer> findTargetUserCount(@Param("statPeriod") String statPeriod);

    /**
     * 按统计期间 UPSERT 一条运营报告。
     *
     * <p><b>写四个指标</b>：{@code covered_user_count}、{@code week_active_count}、
     * {@code usage_freq} 全部来自提交记录；{@code coverage_rate} 只有在
     * {@code target_user_count} 已有值时才由调用方算出，否则传 null。</p>
     *
     * <p>{@code target_user_count} **不在语句里出现** —— 它是业务目标、只能由人工或外部导入提供；
     * 插入时保持 NULL，更新时也不会被覆盖。</p>
     *
     * <p>{@code coverage_rate} 用 {@code COALESCE(excluded, 原值)}：算得出来就更新，
     * 算不出来（目标人数为空）就保留原值，不会把人工填的覆盖率冲成 NULL。</p>
     *
     * @param statPeriod       统计期间，形如 2026-Q3
     * @param coveredUserCount 区间内去重提交人数（NOT NULL 列，必填）
     * @param weekActiveCount  近 7 天去重活跃人数
     * @param usageFreq        使用频次（次/人/周），周活跃为 0 时传 null
     * @param coverageRate     覆盖率（%）= 覆盖人数 / 目标人数；目标为空时传 null
     * @param createdTime      本次统计时间（yyyy-MM-dd HH:mm:ss）
     * @return 受影响行数
     */
    @Insert("INSERT INTO op_report (stat_period, covered_user_count, week_active_count, usage_freq, "
            + "coverage_rate, created_time) "
            + "VALUES (#{statPeriod}, #{coveredUserCount}, #{weekActiveCount}, #{usageFreq}, "
            + "#{coverageRate}, #{createdTime}) "
            + "ON CONFLICT (stat_period) DO UPDATE SET "
            + "covered_user_count = excluded.covered_user_count, "
            + "week_active_count  = excluded.week_active_count, "
            + "usage_freq         = excluded.usage_freq, "
            + "coverage_rate      = COALESCE(excluded.coverage_rate, op_report.coverage_rate), "
            + "created_time       = excluded.created_time")
    int upsertComputed(
            @Param("statPeriod") String statPeriod,
            @Param("coveredUserCount") int coveredUserCount,
            @Param("weekActiveCount") int weekActiveCount,
            @Param("usageFreq") Double usageFreq,
            @Param("coverageRate") Double coverageRate,
            @Param("createdTime") String createdTime);
}
