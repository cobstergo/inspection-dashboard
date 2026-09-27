package com.inspectstats.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.Texts;
import com.inspectstats.mapper.EmployeeMapper;

/**
 * 员工与部门维度表同步服务。
 *
 * <p>职责有两块：</p>
 * <ol>
 *   <li><b>按工号补全单个员工</b>（{@link #syncByEmpNo(String)}）——
 *       上报接口在落库后调用它，把姓名、部门等资料补进 {@code employee} 表</li>
 *   <li><b>全量刷新部门树</b>（{@link #refreshDepartments()}）——
 *       从 {@link EmployeeInfoService} 拉取最新组织架构，UPSERT 进 {@code department} 表；
 *       另有一个每日定时任务兜底</li>
 * </ol>
 *
 * <p><b>数据来源是预留的。</b> 当前的 {@link StubEmployeeInfoService} 永远返回空，
 * 因此两个方法都不会写入任何数据 —— 链路通、不报错、留白。接入真实数据源后自动生效。</p>
 */
@Service
public class EmployeeSyncService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeSyncService.class);

    private final EmployeeInfoService employeeInfoService;
    private final EmployeeMapper employeeMapper;

    /**
     * 构造服务。
     *
     * @param employeeInfoService 员工与部门基础信息的数据来源；默认注入的是永远返回空的占位实现
     * @param employeeMapper      员工表与部门维度表的写入 Mapper
     */
    public EmployeeSyncService(EmployeeInfoService employeeInfoService, EmployeeMapper employeeMapper) {
        this.employeeInfoService = employeeInfoService;
        this.employeeMapper = employeeMapper;
    }

    /**
     * 按工号补全（或刷新）员工资料。
     *
     * <p>查到就 UPSERT 进 {@code employee}；查不到（含数据源未接入）直接返回 false，
     * **不抛异常** —— 调用方是上报主流程，不能因为资料查不到而让上报失败。</p>
     *
     * @param empNo 工号
     * @return true 表示本次确实写入/刷新了员工资料
     */
    public boolean syncByEmpNo(String empNo) {
        Optional<String> requested = Texts.trimmed(empNo);
        if (requested.isEmpty()) {
            return false;
        }
        return requested
                .flatMap(employeeInfoService::findByEmpNo)
                .map(this::upsertProfile)
                .orElseGet(() -> {
                    log.debug("Employee not found in source, skipping profile fill: empNo={}", requested.get());
                    return false;
                });
    }

    /**
     * 把查到的员工资料 UPSERT 进 {@code employee} 表。
     *
     * @param info 数据源返回的员工资料
     * @return 恒为 true，便于在 Optional 链上表达「确实写入了」
     */
    private boolean upsertProfile(EmployeeInfoService.EmployeeInfo info) {
        employeeMapper.upsertEmployee(
                info.empNo(),
                info.empName(),
                info.deptId(),
                info.email(),
                info.status(),
                DateRanges.formatTimestamp(LocalDateTime.now()));
        log.info(
                "Employee profile filled: empNo={}, empName={}, deptId={}",
                info.empNo(),
                info.empName(),
                info.deptId());
        return true;
    }

    /**
     * 全量刷新部门维度表。
     *
     * <p>数据源返回空列表时**保持原表不变**（不做删除），避免数据源临时不可用把组织架构清空。
     * 数据源若返回 {@code null}，同样按「没有可刷新的数据」处理。</p>
     *
     * @return 本次刷新的部门节点数；0 表示数据源未返回数据
     */
    public int refreshDepartments() {
        List<EmployeeInfoService.DepartmentInfo> departments =
                Optional.ofNullable(employeeInfoService.fetchDepartments()).orElseGet(List::of);
        if (departments.isEmpty()) {
            log.debug("Department source returned no data, skipping refresh (table left unchanged)");
            return 0;
        }
        int count = 0;
        for (EmployeeInfoService.DepartmentInfo dept : departments) {
            employeeMapper.upsertDepartment(dept.deptId(), dept.parentId(), dept.deptName(), dept.deptLevel());
            count++;
        }
        log.info(
                "Department table refreshed: {} nodes upserted, {} rows in total",
                count,
                employeeMapper.countDepartments());
        return count;
    }

    /**
     * 每日兜底刷新部门维度表。
     *
     * <p>默认每天 02:00 执行，可用 {@code inspect.schedule.department-refresh-cron} 覆盖。
     * 数据源未接入时是一次空操作。</p>
     */
    @Scheduled(cron = "${inspect.schedule.department-refresh-cron:0 0 2 * * *}")
    public void refreshDepartmentsDaily() {
        try {
            refreshDepartments();
        } catch (Exception e) {
            // 定时任务不能因为一次失败而停摆
            log.error("Scheduled department refresh failed", e);
        }
    }
}
