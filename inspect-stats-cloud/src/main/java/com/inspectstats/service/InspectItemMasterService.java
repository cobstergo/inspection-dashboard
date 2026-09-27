package com.inspectstats.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * 巡检项主数据刷新服务。
 *
 * <p><b>巡检项基本信息是随应用内置的</b>，不是由上报接口创建的。本服务把
 * {@code classpath:inspect-item-master.sql} 里的巡检项目录 UPSERT 进 {@code insp_item} 表：</p>
 * <ul>
 *   <li><b>启动时</b>执行一次（{@link ApplicationReadyEvent}）—— 保证新库/新版本一上线就有完整目录</li>
 *   <li><b>每天</b>再执行一次（默认 01:30，见 {@code inspect.schedule.item-refresh-cron}）</li>
 * </ul>
 *
 * <p>脚本是幂等的（{@code ON CONFLICT (item_id) DO UPDATE}），重复执行只会把已有巡检项
 * 刷新为主数据里的值，不会产生重复行，也不会动 {@code insp_submit_record}。</p>
 *
 * <p>执行失败只记日志、不阻断启动 —— 例如老库还没做列迁移时，上报与看板仍应可用。</p>
 */
@Service
public class InspectItemMasterService {

    private static final Logger log = LoggerFactory.getLogger(InspectItemMasterService.class);

    /** 内置巡检项目录脚本（classpath 相对路径） */
    private static final String MASTER_SCRIPT = "inspect-item-master.sql";

    private final DataSource dataSource;

    public InspectItemMasterService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 应用启动完成后灌入/刷新一次巡检项主数据。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStartup() {
        refreshQuietly("启动");
    }

    /**
     * 每日刷新巡检项主数据。
     *
     * <p>默认 01:30 执行，可用 {@code inspect.schedule.item-refresh-cron} 覆盖。</p>
     */
    @Scheduled(cron = "${inspect.schedule.item-refresh-cron:0 30 1 * * *}")
    public void refreshDaily() {
        refreshQuietly("每日任务");
    }

    /**
     * 执行一次主数据刷新。
     *
     * @return 刷新后 {@code insp_item} 的行数
     * @throws Exception 脚本执行失败时抛出（由调用方决定如何处理）
     */
    public int refresh() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(conn,
                    new EncodedResource(new ClassPathResource(MASTER_SCRIPT), StandardCharsets.UTF_8));
            return countItems(conn);
        }
    }

    /**
     * 刷新并吞掉异常，只记日志。定时任务与启动钩子用这个入口，
     * 避免一次刷新失败把应用带崩或让定时任务停摆。
     *
     * @param trigger 触发来源，仅用于日志
     */
    private void refreshQuietly(String trigger) {
        try {
            int count = refresh();
            log.info("巡检项主数据已刷新（{}）：当前 insp_item 共 {} 条", trigger, count);
        } catch (Exception e) {
            log.error("巡检项主数据刷新失败（{}），本次跳过；上报与看板不受影响", trigger, e);
        }
    }

    private int countItems(Connection conn) throws Exception {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM insp_item")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
