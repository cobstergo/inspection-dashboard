package com.inspectstats.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.inspectstats.common.DateRanges;
import com.inspectstats.mapper.InspectIngestMapper;

/**
 * 历史数据保留策略。
 *
 * <p>上报是持续写入的：一台设备每周跑一次巡检，几百台设备一年就是几万行，
 * 现场规模大时 {@code insp_submit_record} 会成为库里唯一的增长源。本服务按保留天数
 * 清理过期记录，避免磁盘与查询性能被历史数据慢慢拖垮。</p>
 *
 * <p><b>默认关闭</b>（{@code inspect.retention.enabled=false}）。删数据不可逆，
 * 是否保留、保留多久取决于现场的审计要求，必须由部署方显式开启并写入运维规范。
 * 开启方式：</p>
 *
 * <pre>
 * inspect:
 *   retention:
 *     enabled: true
 *     submit-record-days: 730
 * </pre>
 *
 * <p>删除是「早于今天-N 天」的整段删除，按 {@code submit_time} 走索引，不会全表扫描；
 * 但一次删除量可能很大，因此放在凌晨的低峰时段执行。</p>
 */
@Service
public class DataRetentionService {

    private static final Logger log = LoggerFactory.getLogger(DataRetentionService.class);

    private final InspectIngestMapper ingestMapper;

    /** 是否启用清理；默认关闭，见类注释 */
    @Value("${inspect.retention.enabled:false}")
    private boolean enabled;

    /** 提交记录保留天数；早于「今天 - 该天数」的记录会被删除 */
    @Value("${inspect.retention.submit-record-days:730}")
    private int submitRecordDays;

    /**
     * 构造服务。
     *
     * @param ingestMapper 提交记录 Mapper，提供按时间删除的方法
     */
    public DataRetentionService(InspectIngestMapper ingestMapper) {
        this.ingestMapper = ingestMapper;
    }

    /**
     * 执行一次清理。
     *
     * @return 删除的提交记录条数；未启用时返回 0
     * @throws IllegalArgumentException 保留天数小于 1 时抛出（配置写错就报错，不要静默全删）
     */
    @Transactional
    public int purgeExpiredSubmitRecords() {
        if (!enabled) {
            log.debug("Retention is disabled (inspect.retention.enabled=false), nothing purged");
            return 0;
        }
        if (submitRecordDays < 1) {
            throw new IllegalArgumentException(
                    "inspect.retention.submit-record-days must be >= 1, got " + submitRecordDays);
        }

        String boundary = DateRanges.startOfDay(DateRanges.todayUtc().minusDays(submitRecordDays));
        int deleted = ingestMapper.deleteSubmitRecordsBefore(boundary);
        if (deleted > 0) {
            log.info(
                    "Retention purged submit records older than {} (keep {} days): {} rows deleted",
                    boundary,
                    submitRecordDays,
                    deleted);
        } else {
            log.debug("Retention found nothing to purge (boundary {})", boundary);
        }
        return deleted;
    }

    /**
     * 是否启用了清理。
     *
     * @return true 表示已启用
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 每日清理定时任务。
     *
     * <p>默认 03:15 执行，可用 {@code inspect.schedule.retention-cron} 覆盖；
     * 未启用时直接跳过（不进入清理逻辑，也就不会碰数据库）。
     * 失败只记日志 —— 定时任务不能因为一次失败而停摆。</p>
     */
    @Scheduled(cron = "${inspect.schedule.retention-cron:0 15 3 * * *}")
    public void purgeDaily() {
        if (!enabled) {
            return;
        }
        try {
            purgeExpiredSubmitRecords();
        } catch (Exception e) {
            log.error("Retention purge failed, skipped (historical rows are kept)", e);
        }
    }
}
