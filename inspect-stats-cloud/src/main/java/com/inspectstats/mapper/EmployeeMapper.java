package com.inspectstats.mapper;

import java.util.Map;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 员工表 {@code employee} 的读写 Mapper（MyBatis，注解式 SQL）。
 *
 * <p>配合 {@code EmployeeSyncService}：按工号把员工姓名与部门补全进 {@code employee}。
 * 上报接口**不直接**调用本 Mapper。</p>
 *
 * <p><b>部门只有一个名称字段</b>（{@code dept_id} / {@code dept_name}），没有部门维度表，
 * 因此本 Mapper 里没有部门表的 UPSERT —— 部门名称由 {@code EmployeeInfoService} 直接给出。</p>
 *
 * <p>UPSERT 用 {@code INSERT ... ON CONFLICT ... DO UPDATE}，该语法在 SQLite 3.24+ 与
 * PostgreSQL 9.5+ 上均可执行，因此不需要方言分支。</p>
 *
 * <p><b>入参一律用参数对象</b>（{@link EmployeeParam}）：平铺的 {@code @Param} 在调用点
 * 看不出谁是谁，加一个字段就要改签名与全部调用方；收成 record 后，MyBatis 3.5 会通过
 * record 的访问器取值（{@code Reflector#addRecordGetMethods}），SQL 里的 {@code #{empNo}} 照旧写。
 * 单参数方法仍保留 {@code @Param}。</p>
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
    @Insert("INSERT INTO employee (emp_no, emp_name, dept_id, dept_name, email, status, created_time) "
            + "VALUES (#{empNo}, #{empName}, #{deptId}, #{deptName}, #{email}, #{status}, #{createdTime}) "
            + "ON CONFLICT (emp_no) DO UPDATE SET "
            + "emp_name  = excluded.emp_name, "
            + "dept_id   = excluded.dept_id, "
            + "dept_name = excluded.dept_name, "
            + "email     = excluded.email, "
            + "status    = excluded.status")
    int upsertEmployee(EmployeeParam employee);

    /**
     * 判断员工是否已建档。
     *
     * @param empNo 工号
     * @return 1 表示已存在
     */
    @Select("SELECT COUNT(*) FROM employee WHERE emp_no = #{empNo}")
    int countEmployee(@Param("empNo") String empNo);

    /**
     * 读取员工所在部门，供「巡检项所属部门」回填使用。
     *
     * <p>返回值用 {@code Map} 是为了与其它聚合查询保持一致，同时也因为「员工不存在」
     * 需要落回 {@code null} —— MyBatis 不支持把 {@link java.util.Optional} 作为返回值，
     * 只能由调用方（{@code EmployeeSyncService#findDepartment}）包成 {@code Optional}。</p>
     *
     * @param empNo 工号
     * @return 一行 {@code dept_id} / {@code dept_name}；员工不存在时为 null
     */
    @Select("SELECT dept_id, dept_name FROM employee WHERE emp_no = #{empNo}")
    Map<String, Object> findDepartmentByEmpNo(@Param("empNo") String empNo);

    /**
     * {@code employee} 表的一次写入（新增或刷新）。
     *
     * @param empNo       工号（主键）
     * @param empName     姓名
     * @param deptId      所在部门编码，可为 null
     * @param deptName    所在部门名称，可为 null
     * @param email       邮箱，可为 null
     * @param status      在职状态，可为 null
     * @param createdTime 建档时间（yyyy-MM-dd HH:mm:ss，UTC）；已存在时不覆盖原值
     */
    record EmployeeParam(
            String empNo,
            String empName,
            String deptId,
            String deptName,
            String email,
            String status,
            String createdTime) {}
}
