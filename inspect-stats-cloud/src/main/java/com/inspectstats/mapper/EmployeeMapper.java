package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 员工与部门维度表的写入 Mapper（MyBatis，注解式 SQL）。
 *
 * <p>配合 {@code EmployeeSyncService}：按工号把员工姓名/部门补全进 {@code employee}，
 * 并用最新的部门信息刷新 {@code department}。上报接口**不直接**调用本 Mapper。</p>
 *
 * <p>两条 UPSERT 都用 {@code INSERT ... ON CONFLICT ... DO UPDATE}，
 * 该语法在 SQLite 3.24+ 与 PostgreSQL 9.5+ 上均可执行，因此不需要方言分支。</p>
 *
 * <p><b>入参一律用参数对象</b>（本文件末尾的 {@code EmployeeParam} / {@code DepartmentParam}）：
 * 六个平铺的 {@code @Param} 在调用点看不出谁是谁，加一个字段就要改签名与全部调用方；
 * 收成 record 后，MyBatis 3.5 会通过 record 的访问器取值（{@code Reflector#addRecordGetMethods}），
 * SQL 里的 {@code #{empNo}} 照旧写。</p>
 */
@Mapper
public interface EmployeeMapper {
    /**
     * 新增或刷新一条员工记录。已存在时**整条更新**（姓名、部门、邮箱、状态），
     * 因为本 Mapper 的语义就是「用最新资料覆盖旧资料」。
     *
     * @param employee 员工资料，字段含义见 {@link EmployeeParam}
     * @return 受影响行数
     */
    @Insert("INSERT INTO employee (emp_no, emp_name, dept_id, email, status, created_time) "
            + "VALUES (#{empNo}, #{empName}, #{deptId}, #{email}, #{status}, #{createdTime}) "
            + "ON CONFLICT (emp_no) DO UPDATE SET "
            + "emp_name = excluded.emp_name, "
            + "dept_id  = excluded.dept_id, "
            + "email    = excluded.email, "
            + "status   = excluded.status")
    int upsertEmployee(EmployeeParam employee);

    /**
     * 新增或刷新一个部门节点（部门树的一层）。
     *
     * @param department 部门节点，字段含义见 {@link DepartmentParam}
     * @return 受影响行数
     */
    @Insert("INSERT INTO department (dept_id, parent_id, dept_name, dept_level) "
            + "VALUES (#{deptId}, #{parentId}, #{deptName}, #{deptLevel}) "
            + "ON CONFLICT (dept_id) DO UPDATE SET "
            + "parent_id  = excluded.parent_id, "
            + "dept_name  = excluded.dept_name, "
            + "dept_level = excluded.dept_level")
    int upsertDepartment(DepartmentParam department);

    /**
     * 判断员工是否已建档。
     *
     * @param empNo 工号
     * @return 1 表示已存在
     */
    @Select("SELECT COUNT(*) FROM employee WHERE emp_no = #{empNo}")
    int countEmployee(@Param("empNo") String empNo);

    /**
     * 部门节点总数，用于同步结果统计与日志。
     *
     * @return department 表行数
     */
    @Select("SELECT COUNT(*) FROM department")
    int countDepartments();

    /**
     * {@code employee} 表的一次写入（新增或刷新）。
     *
     * @param empNo       工号（主键）
     * @param empName     姓名
     * @param deptId      所属部门（叶子部门）编码，可为 null
     * @param email       邮箱，可为 null
     * @param status      在职状态，可为 null
     * @param createdTime 建档时间（yyyy-MM-dd HH:mm:ss，UTC）；已存在时不覆盖原值
     */
    record EmployeeParam(
            String empNo, String empName, String deptId, String email, String status, String createdTime) {}

    /**
     * {@code department} 表的一个节点（部门树的一层）。
     *
     * @param deptId    部门编码（主键）
     * @param parentId  上级部门编码，根节点为 null
     * @param deptName  部门名称
     * @param deptLevel 层级：1 一层 ~ 6 六层
     */
    record DepartmentParam(String deptId, String parentId, String deptName, int deptLevel) {}
}
