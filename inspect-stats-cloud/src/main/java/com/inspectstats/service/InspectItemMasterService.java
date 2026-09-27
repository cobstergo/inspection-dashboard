package com.inspectstats.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
 *   <li><b>启动时</b>执行一次（{@link ApplicationReadyEvent}）</li>
 *   <li><b>每天</b>再执行一次（默认 01:30，见 {@code inspect.schedule.item-refresh-cron}）</li>
 * </ul>
 *
 * <p><b>自动灌入默认关闭</b>（{@code inspect.item-master.auto-load: false}）：
 * 目录文件当前为空，两个入口都会直接跳过。要启用内置目录，把该配置改为 {@code true}
 * 并往 {@code inspect-item-master.sql} 里填数据即可；也可以随时手工执行那个脚本
 * （{@link #refresh()} 保持 public，就是为了保留这条路径）。</p>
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

    /**
     * 是否在启动时与每日任务中自动重放内置目录。
     *
     * <p>默认 {@code false} —— 目录文件为空时重放本来也是空操作，关掉是为了让意图明确：
     * 不启用内置目录时，应用绝不会往 {@code insp_item} 写任何东西。</p>
     */
    @Value("${inspect.item-master.auto-load:false}")
    private boolean autoLoad;

    /**
     * 构造服务。
     *
     * @param dataSource 数据源；刷新时从它取一条独立连接来重放内置目录脚本
     */
    public InspectItemMasterService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 应用启动完成后灌入/刷新一次巡检项主数据；自动灌入关闭时直接跳过。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStartup() {
        if (!autoLoad) {
            log.info("Item catalogue auto-load is disabled (inspect.item-master.auto-load=false), "
                    + "skipping startup load");
            return;
        }
        refreshQuietly("startup");
    }

    /**
     * 每日刷新巡检项主数据；自动灌入关闭时直接跳过。
     *
     * <p>默认 01:30 执行，可用 {@code inspect.schedule.item-refresh-cron} 覆盖。</p>
     */
    @Scheduled(cron = "${inspect.schedule.item-refresh-cron:0 30 1 * * *}")
    public void refreshDaily() {
        if (!autoLoad) {
            return;
        }
        refreshQuietly("daily");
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
            log.info("Item catalogue refreshed ({}): {} rows in insp_item", trigger, count);
        } catch (Exception e) {
            log.error("Item catalogue refresh failed ({}), skipped; ingest and dashboard are unaffected",
                    trigger, e);
        }
    }

    private int countItems(Connection conn) throws Exception {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM insp_item")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
