package com.inspectstats.service;

import java.util.List;
import java.util.Optional;

/**
 * 员工与部门基础信息的**数据来源接口**（预留）。
 *
 * <p>上报报文只携带工号，姓名、部门、邮箱等资料需要另行查询。本接口就是这个查询入口 ——
 * 至于数据从哪来（HR 系统、组织架构服务、内部主数据平台……）由实现类决定，
 * 应用本身不关心。</p>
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
     * 拉取最新的部门维度数据（全量）。
     *
     * <p>用于刷新 {@code department} 表。返回空列表表示「本次没有可刷新的数据」，
     * 调用方应当**保持原表不变**，而不是清空它。</p>
     *
     * @return 部门节点列表；数据源未接入时返回空列表
     */
    List<DepartmentInfo> fetchDepartments();

    /**
     * 员工基本信息。
     *
     * @param empNo  工号
     * @param empName 姓名
     * @param deptId 所属部门（叶子部门）编码，可为 null
     * @param email  邮箱，可为 null
     * @param status 在职状态，可为 null
     */
    record EmployeeInfo(String empNo, String empName, String deptId, String email, String status) {
    }

    /**
     * 部门节点信息。
     *
     * @param deptId    部门编码
     * @param parentId  上级部门编码，根节点为 null
     * @param deptName  部门名称
     * @param deptLevel 层级：1 一层 ~ 6 六层
     */
    record DepartmentInfo(String deptId, String parentId, String deptName, int deptLevel) {
    }
}
