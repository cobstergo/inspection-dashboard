package com.inspectstats.service;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.RowValues;
import com.inspectstats.common.Texts;
import com.inspectstats.mapper.EmployeeMapper;

/**
 * 员工资料同步服务。
 *
 * <p>职责有两个，都围绕「按工号补全员工」这一件事：</p>
 * <ol>
 *   <li><b>补全员工资料</b>（{@link #syncByEmpNo(String)}）——
 *       上报接口在落库时调用它，把姓名、部门补进 {@code employee} 表</li>
 *   <li><b>回查员工所在部门</b>（{@link #findDepartment(String)}）——
 *       上报接口据此把上报人的部门写成巡检项的**所属部门**</li>
 * </ol>
 *
 * <p><b>数据来源是预留的。</b> 当前的 {@link StubEmployeeInfoService} 永远返回空，
 * 因此补全不会写入任何数据 —— 链路通、不报错、留白。接入真实数据源后自动生效。</p>
 *
 * <p>部门没有独立的维度表，也没有定时刷新任务：部门就是员工身上的
 * {@code dept_id} / {@code dept_name} 两个字段，跟着员工资料一起更新。</p>
 */
@Service
public class EmployeeSyncService {
    private static final Logger log = LoggerFactory.getLogger(EmployeeSyncService.class);

    private final EmployeeInfoService employeeInfoService;
    private final EmployeeMapper employeeMapper;

    /**
     * 构造服务。
     *
     * @param employeeInfoService 员工基础信息的数据来源；默认注入的是永远返回空的占位实现
     * @param employeeMapper      员工表的写入 Mapper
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
     * 回查员工所在部门。
     *
     * <p>只认「有部门名称」的记录：巡检项的所属部门要展示名称，只拿到编码没有意义，
     * 因此名称缺失时按「查不到」处理。</p>
     *
     * @param empNo 工号
     * @return 员工所在部门；员工不存在或部门名称为空时返回 {@link Optional#empty()}
     */
    public Optional<EmployeeDept> findDepartment(String empNo) {
        return Texts.trimmed(empNo)
                .flatMap(no -> Optional.ofNullable(employeeMapper.findDepartmentByEmpNo(no)))
                .flatMap(row -> RowValues.optStr(row, "dept_name")
                        .map(name -> new EmployeeDept(
                                RowValues.optStr(row, "dept_id").orElse(null), name)));
    }

    /**
     * 把查到的员工资料 UPSERT 进 {@code employee} 表。
     *
     * @param info 数据源返回的员工资料
     * @return 恒为 true，便于在 Optional 链上表达「确实写入了」
     */
    private boolean upsertProfile(EmployeeInfoService.EmployeeInfo info) {
        employeeMapper.upsertEmployee(new EmployeeMapper.EmployeeParam(
                info.empNo(),
                info.empName(),
                info.deptId(),
                info.deptName(),
                info.email(),
                info.status(),
                DateRanges.nowTimestamp()));
        log.info(
                "Employee profile filled: empNo={}, empName={}, deptId={}, deptName={}",
                info.empNo(),
                info.empName(),
                info.deptId(),
                info.deptName());
        return true;
    }

    /**
     * 员工所在部门（编码 + 名称）。
     *
     * @param deptId   部门编码，可为 null
     * @param deptName 部门名称，一定有值 —— 空白结果在 {@link #findDepartment(String)} 里已被过滤
     */
    public record EmployeeDept(String deptId, String deptName) {}
}
