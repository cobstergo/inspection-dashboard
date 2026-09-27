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
 */
@Mapper
public interface EmployeeMapper {

    /**
     * 新增或刷新一条员工记录。已存在时**整条更新**（姓名、部门、邮箱、状态），
     * 因为本 Mapper 的语义就是「用最新资料覆盖旧资料」。
     *
     * @param empNo       工号
     * @param empName     姓名
     * @param deptId      所属部门（叶子部门），可为空
     * @param email       邮箱，可为空
     * @param status      在职状态，可为空
     * @param createdTime 建档时间（yyyy-MM-dd HH:mm:ss）；已存在时不覆盖原值
     * @return 受影响行数
     */
    @Insert("INSERT INTO employee (emp_no, emp_name, dept_id, email, status, created_time) " +
            "VALUES (#{empNo}, #{empName}, #{deptId}, #{email}, #{status}, #{createdTime}) " +
            "ON CONFLICT (emp_no) DO UPDATE SET " +
            "emp_name = excluded.emp_name, " +
            "dept_id  = excluded.dept_id, " +
            "email    = excluded.email, " +
            "status   = excluded.status")
    int upsertEmployee(@Param("empNo") String empNo,
                       @Param("empName") String empName,
                       @Param("deptId") String deptId,
                       @Param("email") String email,
                       @Param("status") String status,
                       @Param("createdTime") String createdTime);

    /**
     * 新增或刷新一个部门节点（部门树的一层）。
     *
     * @param deptId    部门编码
     * @param parentId  上级部门编码，根为 null
     * @param deptName  部门名称
     * @param deptLevel 层级：1 一层 ~ 6 六层
     * @return 受影响行数
     */
    @Insert("INSERT INTO department (dept_id, parent_id, dept_name, dept_level) " +
            "VALUES (#{deptId}, #{parentId}, #{deptName}, #{deptLevel}) " +
            "ON CONFLICT (dept_id) DO UPDATE SET " +
            "parent_id  = excluded.parent_id, " +
            "dept_name  = excluded.dept_name, " +
            "dept_level = excluded.dept_level")
    int upsertDepartment(@Param("deptId") String deptId,
                         @Param("parentId") String parentId,
                         @Param("deptName") String deptName,
                         @Param("deptLevel") int deptLevel);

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
}
