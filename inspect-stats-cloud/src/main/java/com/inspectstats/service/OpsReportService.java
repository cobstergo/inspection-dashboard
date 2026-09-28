package com.inspectstats.service;

import java.time.LocalDate;
import java.util.OptionalDouble;
import java.util.OptionalInt;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.TimeRange;
import com.inspectstats.mapper.OpReportMapper;

/**
 * 运营对比分析报告自动统计服务。
 *
 * <p>按提交记录（{@code insp_submit_record}）自动算出当期运营指标并 UPSERT 进
 * {@code op_report} 表，供看板第 4 个页签「运营对比分析」做期间环比。</p>
 *
 * <p><b>能算出来的指标</b></p>
 * <ul>
 *   <li>{@code covered_user_count} —— 当季去重提交人数</li>
 *   <li>{@code week_active_count} —— 近 7 天去重活跃人数</li>
 *   <li>{@code usage_freq} —— 近 7 天提交次数 ÷ 近 7 天活跃人数</li>
 *   <li>{@code coverage_rate} —— 覆盖人数 ÷ 目标人数，**仅当目标人数已有值时才计算**</li>
 * </ul>
 *
 * <p><b>算不出来的指标（保持 NULL，不编造）</b></p>
 * <ul>
 *   <li>{@code target_user_count} —— 目标人数是业务目标，提交记录里没有</li>
 * </ul>
 *
 * <p>该值一旦由人工或外部导入填过，本服务**不会覆盖**它
 * （UPSERT 的 UPDATE 分支里没有这一列）。{@code coverage_rate} 则是
 * 「算得出来就更新、算不出来就保留原值」—— 见 {@code OpReportMapper.upsertComputed}。</p>
 *
 * <p>另：「累计反馈」「闭环率」原先也在本表内，但依赖反馈系统、恒为 NULL，
 * 已连同「运营对比分析」页面上的对应指标一并从表中删除。</p>
 *
 * <p><b>触发时机</b></p>
 * <ul>
 *   <li>启动时：仅当已有提交记录时才统计一次，避免空库写出全 0 的垃圾行</li>
 *   <li>每天：默认 01:45，可用 {@code inspect.schedule.ops-report-cron} 覆盖</li>
 * </ul>
 */
@Service
public class OpsReportService {
    private static final Logger log = LoggerFactory.getLogger(OpsReportService.class);

    /** 「周活跃」的回看天数 */
    private static final int WEEK_DAYS = 7;

    private final OpReportMapper opReportMapper;

    /**
     * 构造服务。
     *
     * @param opReportMapper 运营报告的读写 Mapper；既读目标人数，也写自动统计结果
     */
    public OpsReportService(OpReportMapper opReportMapper) {
        this.opReportMapper = opReportMapper;
    }

    /**
     * 本次统计的结果，便于调用方记录日志或测试断言。
     *
     * <p>这是「输出边界」：{@code usageFreq} 沿用可空的 {@code Double} 而不是
     * {@code Optional}（记录/DTO 里放 Optional 会被 Jackson 序列化成
     * {@code {"present":false}}，也会让下游多一层拆包），
     * 「分母为 0、算不出来」就显式写 {@code null}。</p>
     *
     * @param statPeriod       统计期间（YYYY-QN）
     * @param coveredUserCount 当期去重提交人数
     * @param weekActiveCount  近 7 天去重活跃人数
     * @param usageFreq        使用频次；周活跃为 0 时为 null
     */
    public record OpsReportResult(String statPeriod, int coveredUserCount, int weekActiveCount, Double usageFreq) {}

    /**
     * 统计当前季度的运营指标并写入 {@code op_report}。
     *
     * @return 本次统计结果
     */
    @Transactional
    public OpsReportResult computeCurrentPeriod() {
        LocalDate today = DateRanges.todayUtc();
        String statPeriod = DateRanges.quarterLabel(today);

        // 当期：本季度 [季度首日, 下季度首日)
        String periodStart = DateRanges.startOfDay(DateRanges.quarterStart(today));
        String periodEnd = DateRanges.startOfDay(DateRanges.quarterEndExclusive(today));

        // 近 7 天：[今天-6天 00:00, 明天 00:00)
        String weekStart = DateRanges.startOfDay(today.minusDays(WEEK_DAYS - 1L));
        String weekEnd = DateRanges.endOfDayExclusive(today);

        int covered = opReportMapper.countDistinctUsers(new TimeRange(periodStart, periodEnd));
        int weekActive = opReportMapper.countDistinctUsers(new TimeRange(weekStart, weekEnd));
        int weekSubmits = opReportMapper.countSubmits(new TimeRange(weekStart, weekEnd));

        // 使用频次 = 活跃人次 / 周活跃人数；分母为 0 时无法定义，留空而不是写 0
        OptionalDouble usageFreq = weekActive > 0
                ? OptionalDouble.of(Math.round(weekSubmits * 10.0 / weekActive) / 10.0)
                : OptionalDouble.empty();

        // 覆盖率 = 覆盖人数 / 目标人数。目标人数只能由人工或外部导入提供，
        // 因此先读当期已有的值：有值就顺手算出来，没有就继续留空（不编造分母）。
        // Mapper 返回的是 java.util.Optional（MyBatis 只认它，见 OpReportMapper 注释），
        // 这里立刻转成 OptionalInt —— 服务内部的数值缺失一律用原始类型 Optional。
        OptionalInt targetUsers = opReportMapper.findTargetUserCount(statPeriod).stream()
                .mapToInt(Integer::intValue)
                .findFirst();
        OptionalDouble coverageRate = targetUsers.isPresent() && targetUsers.getAsInt() > 0
                ? OptionalDouble.of(Math.round(covered * 1000.0 / targetUsers.getAsInt()) / 10.0)
                : OptionalDouble.empty();

        // 两个 Optional 在这里落到数据库参数上：表里允许 NULL，且「未知」必须与 0 分开
        opReportMapper.upsertComputed(new OpReportMapper.OpsReportParam(
                statPeriod,
                covered,
                weekActive,
                nullable(usageFreq),
                nullable(coverageRate),
                DateRanges.nowTimestamp()));

        log.info(
                "Ops report computed: period={}, coveredUsers={}, weekActive={}, usageFreq={}, "
                        + "targetUsers={}, coverageRate={}",
                statPeriod,
                covered,
                weekActive,
                nullable(usageFreq),
                nullable(targetUsers),
                nullable(coverageRate));
        return new OpsReportResult(statPeriod, covered, weekActive, nullable(usageFreq));
    }

    /**
     * 把原始类型 Optional 转成可空的装箱值。
     *
     * <p>两个去处需要装箱：数据库参数（列允许 NULL）与 DTO / record 字段（JSON 契约要求
     * 用 null 表达「未知」）。</p>
     *
     * @param value 原始值
     * @return 装箱后的小数值；缺失时为 null
     */
    private static Double nullable(OptionalDouble value) {
        return value.isPresent() ? value.getAsDouble() : null;
    }

    /**
     * 把原始类型 Optional 转成可空的装箱值。
     *
     * @param value 原始值
     * @return 装箱后的整数值；缺失时为 null
     */
    private static Integer nullable(OptionalInt value) {
        return value.isPresent() ? value.getAsInt() : null;
    }

    /**
     * 启动时补算一次（仅当已有提交记录）。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void computeOnStartup() {
        computeQuietly("startup");
    }

    /**
     * 每日统计。
     *
     * <p>默认 01:45 执行，可用 {@code inspect.schedule.ops-report-cron} 覆盖。</p>
     */
    @Scheduled(cron = "${inspect.schedule.ops-report-cron:0 45 1 * * *}")
    public void computeDaily() {
        computeQuietly("daily");
    }

    /**
     * 带守卫地统计一次：**库中一条提交记录都没有时直接跳过**，
     * 避免写出「覆盖人数 0」这种没有意义的报告行，污染期间环比。
     *
     * <p>统计失败只记日志 —— 定时任务与启动钩子都不能因为一次失败而中断。</p>
     *
     * @param trigger 触发来源，仅用于日志
     */
    private void computeQuietly(String trigger) {
        try {
            if (opReportMapper.countSubmitRecords() == 0) {
                log.debug("No submit records yet, skipping ops report ({})", trigger);
                return;
            }
            computeCurrentPeriod();
        } catch (Exception e) {
            log.error("Ops report computation failed ({}), skipped", trigger, e);
        }
    }
}
