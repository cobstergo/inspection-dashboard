package com.inspectstats.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.inspectstats.common.DateRanges;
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
        LocalDate today = LocalDate.now();
        String statPeriod = DateRanges.quarterLabel(today);

        // 当期：本季度 [季度首日, 下季度首日)
        String periodStart =
                DateRanges.formatTimestamp(DateRanges.quarterStart(today).atStartOfDay());
        String periodEnd =
                DateRanges.formatTimestamp(DateRanges.quarterEndExclusive(today).atStartOfDay());

        // 近 7 天：[今天-6天 00:00, 明天 00:00)
        String weekStart =
                DateRanges.formatTimestamp(today.minusDays(WEEK_DAYS - 1L).atStartOfDay());
        String weekEnd = DateRanges.formatTimestamp(today.plusDays(1).atStartOfDay());

        int covered = opReportMapper.countDistinctUsers(periodStart, periodEnd);
        int weekActive = opReportMapper.countDistinctUsers(weekStart, weekEnd);
        int weekSubmits = opReportMapper.countSubmits(weekStart, weekEnd);

        // 使用频次 = 活跃人次 / 周活跃人数；分母为 0 时无法定义，留空而不是写 0
        Optional<Double> usageFreq = Optional.of(weekActive)
                .filter(active -> active > 0)
                .map(active -> Math.round(weekSubmits * 10.0 / active) / 10.0);

        // 覆盖率 = 覆盖人数 / 目标人数。目标人数只能由人工或外部导入提供，
        // 因此先读当期已有的值：有值就顺手算出来，没有就继续留空（不编造分母）。
        Optional<Integer> targetUsers = opReportMapper.findTargetUserCount(statPeriod);
        Optional<Double> coverageRate =
                targetUsers.filter(target -> target > 0).map(target -> Math.round(covered * 1000.0 / target) / 10.0);

        // 两个 Optional 在这里落到数据库参数上：表里允许 NULL，且「未知」必须与 0 分开
        opReportMapper.upsertComputed(
                statPeriod,
                covered,
                weekActive,
                usageFreq.orElse(null),
                coverageRate.orElse(null),
                DateRanges.formatTimestamp(LocalDateTime.now()));

        log.info(
                "Ops report computed: period={}, coveredUsers={}, weekActive={}, usageFreq={}, "
                        + "targetUsers={}, coverageRate={}",
                statPeriod,
                covered,
                weekActive,
                usageFreq.orElse(null),
                targetUsers.orElse(null),
                coverageRate.orElse(null));
        return new OpsReportResult(statPeriod, covered, weekActive, usageFreq.orElse(null));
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
