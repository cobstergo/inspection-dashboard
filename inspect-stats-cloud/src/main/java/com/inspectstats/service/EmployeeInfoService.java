package com.inspectstats.service;

import java.util.Optional;

/**
 * 员工基础信息的**数据来源接口**（预留）。
 *
 * <p>上报报文只携带工号，姓名、部门、邮箱等资料需要另行查询。本接口就是这个查询入口 ——
 * 至于数据从哪来（HR 系统、组织架构服务、内部主数据平台……）由实现类决定，
 * 应用本身不关心。</p>
 *
 * <p><b>部门不再是单独的维度表</b>：每个员工只带一个部门编码与一个部门名称，
 * 由实现类一次性给出，调用方不需要再去翻译一棵组织架构树。</p>
 *
 * <p><b>当前默认实现是 {@link StubEmployeeInfoService}：永远返回空。</b>
 * 也就是说链路已接通但不会补全任何数据 —— 看板的员工姓名会回退成工号、部门一列为空，
 * 但不会报错。接入真实数据源时，新增一个实现类并让它取代 Stub 即可，
 * {@link EmployeeSyncService} 无需改动。</p>
 */
public interface EmployeeInfoService {
    /**
     * 按工号查询员工基本信息。
     *
     * @param empNo 工号
     * @return 员工信息；查不到或数据源未接入时返回 {@link Optional#empty()}
     */
    Optional<EmployeeInfo> findByEmpNo(String empNo);

    /**
     * 员工基本信息。
     *
     * @param empNo    工号
     * @param empName  姓名
     * @param deptId   所在部门编码，可为 null
     * @param deptName 所在部门名称，可为 null
     * @param email    邮箱，可为 null
     * @param status   在职状态，可为 null
     */
    record EmployeeInfo(String empNo, String empName, String deptId, String deptName, String email, String status) {}
}
