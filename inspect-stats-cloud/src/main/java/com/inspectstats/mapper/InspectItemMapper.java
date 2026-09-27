package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * Inspection item Mapper (MyBatis, annotation SQL only).
 *
 * <p>Aggregation queries return {@code List<Map<String,Object>>} accessed by column alias.</p>
 *
 * <p>All SQL sticks to the SQLite/PostgreSQL common subset:</p>
 * <ul>
 *   <li>日期截断统一写成 {@code SUBSTR(CAST(col AS TEXT), 1, 10)}，不依赖任何一方的日期函数。
 *       注意 PostgreSQL 需保持默认的 {@code DateStyle=ISO}，否则时间戳的文本形式会变化
 *       （{@code DATE(col)} 在两库下同样可用，且不受 DateStyle 影响，此处选前者是为了
 *       让截断长度可调，便于按月聚合）</li>
 *   <li>季度无法用一条通用 SQL 表达（SQLite 用 {@code strftime}、PostgreSQL 用
 *       {@code to_char}），因此这里只按「年-月」聚合，折算到季度放在 Java 侧完成</li>
 *   <li>字符串拼接用 {@code ||}，条件分支用 {@code CASE WHEN}</li>
 *   <li>不使用 {@code IDENTITY}、{@code COMMENT ON}、{@code ::} 强转、{@code EXTRACT}、
 *       {@code CONCAT} 等任一方专有语法</li>
 * </ul>
 */
@Mapper
public interface InspectItemMapper {

    // ---- KPI 汇总 ----

    /**
     * KPI 汇总：巡检项总数、活跃数、代码总行数。
     *
     * @param productType 产品类型筛选；为 null 表示统计全部类型
     * @return 单行结果，别名 total_items / active_items / total_code_lines
     */
    @Select("<script>" +
            "SELECT COUNT(*) AS total_items, " +
            "COALESCE(SUM(CASE WHEN is_active = 1 THEN 1 ELSE 0 END), 0) AS active_items, " +
            "COALESCE(SUM(code_lines), 0) AS total_code_lines " +
            "FROM insp_item " +
            "<where><if test='productType != null'>product_type = #{productType}</if></where>" +
            "</script>")
    Map<String, Object> kpiTotals(@Param("productType") String productType);

    /**
     * 涉及的产品类型数量。
     *
     * <p>筛选了某个产品类型时结果自然为 1，与看板「筛选后只看该类型」的口径一致。</p>
     *
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 单行结果，别名 cnt
     */
    @Select("<script>" +
            "SELECT COUNT(DISTINCT product_type) AS cnt FROM insp_item " +
            "WHERE product_type IS NOT NULL AND product_type &lt;&gt; '' " +
            "<if test='productType != null'>AND product_type = #{productType}</if>" +
            "</script>")
    Map<String, Object> countProductTypes(@Param("productType") String productType);

    /**
     * 涉及的部门数量（按提交人所属部门去重）。
     *
     * <p>提交记录本身不带产品类型，筛选时才 JOIN 巡检项主表。</p>
     *
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 单行结果，别名 cnt
     */
    @Select("<script>" +
            "SELECT COUNT(DISTINCT e.dept_id) AS cnt " +
            "FROM insp_submit_record r " +
            "JOIN employee e ON e.emp_no = r.emp_no " +
            "<if test='productType != null'>JOIN insp_item i ON i.item_id = r.item_id </if>" +
            "WHERE e.dept_id IS NOT NULL AND e.dept_id &lt;&gt; '' " +
            "<if test='productType != null'>AND i.product_type = #{productType}</if>" +
            "</script>")
    Map<String, Object> countDepartments(@Param("productType") String productType);

    // ---- 图表数据 ----

    /**
     * 按产品类型分组的巡检项数量。
     *
     * @param productType 产品类型筛选；为 null 表示全部（筛选后只剩一个分组）
     * @return 每行 name / cnt
     */
    @Select("<script>" +
            "SELECT COALESCE(product_type, '未分类') AS name, COUNT(*) AS cnt " +
            "FROM insp_item " +
            "<where><if test='productType != null'>product_type = #{productType}</if></where>" +
            "GROUP BY COALESCE(product_type, '未分类') " +
            "ORDER BY cnt DESC" +
            "</script>")
    List<Map<String, Object>> statsByProductType(@Param("productType") String productType);

    /**
     * 按最近提交人所属部门分组的巡检项数量。
     *
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 每行 name / cnt
     */
    @Select("<script>" +
            "SELECT d.dept_name AS name, COUNT(DISTINCT r.item_id) AS cnt " +
            "FROM insp_submit_record r " +
            "JOIN employee e ON e.emp_no = r.emp_no " +
            "JOIN department d ON d.dept_id = e.dept_id " +
            "<if test='productType != null'>JOIN insp_item i ON i.item_id = r.item_id </if>" +
            "<where><if test='productType != null'>i.product_type = #{productType}</if></where>" +
            "GROUP BY d.dept_name " +
            "ORDER BY cnt DESC" +
            "</script>")
    List<Map<String, Object>> statsByDepartment(@Param("productType") String productType);

    /**
     * 按所属模块分组的巡检项数量。
     *
     * <p>「模块」就是 {@code department} 树的**叶子节点**，因此这里直接 JOIN 部门表取名称
     * —— 不再有独立的模块表。{@code insp_item.module_code} 存的是叶子部门的 {@code dept_id}。</p>
     *
     * <p><b>名称回退</b>：部门表尚未同步（{@code EmployeeInfoService} 未接入）时
     * {@code dept_name} 取不到，此时回退显示 {@code module_code} 原值 ——
     * 比把全部巡检项堆进「未分类」更有信息量，也能一眼看出「模块已指派、但部门表是空的」。
     * 只有 {@code module_code} 本身为空才归入「未分类」。</p>
     *
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 每行 name / cnt
     */
    @Select("<script>" +
            "SELECT COALESCE(d.dept_name, i.module_code, '未分类') AS name, COUNT(*) AS cnt " +
            "FROM insp_item i " +
            "LEFT JOIN department d ON d.dept_id = i.module_code " +
            "<where><if test='productType != null'>i.product_type = #{productType}</if></where>" +
            "GROUP BY COALESCE(d.dept_name, i.module_code, '未分类') " +
            "ORDER BY cnt DESC" +
            "</script>")
    List<Map<String, Object>> statsByModule(@Param("productType") String productType);

    /**
     * 按版本号分组的巡检项数量。
     *
     * <p>版本号取自 {@code insp_item.version_code}（最近一次上报使用的模板版本）。
     * 原 {@code insp_item_version} 表已并入主表，因此这里不再需要 JOIN。</p>
     *
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 每行 name / cnt
     */
    @Select("<script>" +
            "SELECT COALESCE(version_code, 'unknown') AS name, COUNT(*) AS cnt " +
            "FROM insp_item " +
            "<where><if test='productType != null'>product_type = #{productType}</if></where>" +
            "GROUP BY COALESCE(version_code, 'unknown') " +
            "ORDER BY cnt DESC" +
            "</script>")
    List<Map<String, Object>> statsByVersion(@Param("productType") String productType);

    /**
     * 区间内每日提交次数。
     *
     * @param start       区间下界（yyyy-MM-dd HH:mm:ss，闭区间）
     * @param end         区间上界（yyyy-MM-dd HH:mm:ss，开区间）
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 每行 d（yyyy-MM-dd）/ cnt
     */
    @Select("<script>" +
            "SELECT SUBSTR(CAST(r.submit_time AS TEXT), 1, 10) AS d, COUNT(*) AS cnt " +
            "FROM insp_submit_record r " +
            "<if test='productType != null'>JOIN insp_item i ON i.item_id = r.item_id </if>" +
            "WHERE r.submit_time &gt;= #{start} AND r.submit_time &lt; #{end} " +
            "<if test='productType != null'>AND i.product_type = #{productType} </if>" +
            "GROUP BY SUBSTR(CAST(r.submit_time AS TEXT), 1, 10) " +
            "ORDER BY d" +
            "</script>")
    List<Map<String, Object>> dailyUpdates(@Param("start") String start,
                                           @Param("end") String end,
                                           @Param("productType") String productType);

    /**
     * 区间内每月提交次数；季度折算在 Service 侧完成，
     * 因为季度提取在 SQLite / PostgreSQL 之间不可移植。
     *
     * @param start       区间下界（yyyy-MM-dd HH:mm:ss，闭区间）
     * @param end         区间上界（yyyy-MM-dd HH:mm:ss，开区间）
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 每行 ym（yyyy-MM）/ added（新增条数）/ active_cnt（去重巡检项数）
     */
    @Select("<script>" +
            "SELECT SUBSTR(CAST(r.submit_time AS TEXT), 1, 7) AS ym, " +
            "SUM(CASE WHEN r.submit_type = '新增' THEN 1 ELSE 0 END) AS added, " +
            "COUNT(DISTINCT r.item_id) AS active_cnt " +
            "FROM insp_submit_record r " +
            "<if test='productType != null'>JOIN insp_item i ON i.item_id = r.item_id </if>" +
            "WHERE r.submit_time &gt;= #{start} AND r.submit_time &lt; #{end} " +
            "<if test='productType != null'>AND i.product_type = #{productType} </if>" +
            "GROUP BY SUBSTR(CAST(r.submit_time AS TEXT), 1, 7) " +
            "ORDER BY ym" +
            "</script>")
    List<Map<String, Object>> monthlyUpdates(@Param("start") String start,
                                             @Param("end") String end,
                                             @Param("productType") String productType);

    // ---- 明细查询 ----

    /**
     * Item detail rows joined with the latest submit record and its submitter.
     *
     * <p>Filtering and ordering are dynamic; {@code orderBy} must already be resolved
     * against a whitelist by the service before it reaches this mapper.</p>
     *
     * @param productType optional product type filter
     * @param keyword     optional lowercase LIKE pattern (already wrapped with %)
     * @param startTime   optional inclusive lower bound on submit time
     * @param endTime     optional exclusive upper bound on submit time
     * @param orderBy     resolved ORDER BY column expression
     * @param orderDir    ASC or DESC
     * @return detail rows keyed by column alias
     */
    @Select("<script>" +
            "SELECT i.item_id, i.module_code, COALESCE(md.dept_name, i.module_code) AS module_name, " +
            "i.item_name_cn, i.item_name_en, " +
            "i.check_category, i.item_category, " +
            "COALESCE(i.version_range, i.version_code) AS version_range, " +
            "i.product_model, i.product_type, " +
            "i.omrp_link, i.is_push, i.onnet_cost_seconds, i.code_lines, i.is_active, " +
            "r.submit_time, e.emp_no, e.emp_name, d.dept_id, d.dept_name " +
            "FROM insp_item i " +
            "LEFT JOIN department md ON md.dept_id = i.module_code " +
            "LEFT JOIN insp_submit_record r ON r.submit_id = (" +
            "SELECT r2.submit_id FROM insp_submit_record r2 WHERE r2.item_id = i.item_id " +
            "ORDER BY r2.submit_time DESC, r2.submit_id DESC LIMIT 1) " +
            "LEFT JOIN employee e ON e.emp_no = r.emp_no " +
            "LEFT JOIN department d ON d.dept_id = e.dept_id " +
            "<where>" +
            "<if test='productType != null'> AND i.product_type = #{productType}</if>" +
            "<if test='keyword != null'> AND (" +
            "LOWER(i.item_id) LIKE #{keyword} " +
            "OR LOWER(i.item_name_cn) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.item_name_en, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.product_model, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.version_range, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.version_code, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.product_type, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.check_category, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.item_category, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(md.dept_name, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.module_code, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(e.emp_name, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(e.emp_no, '')) LIKE #{keyword} " +
            ")</if>" +
            "<if test='startTime != null'> AND r.submit_time &gt;= #{startTime}</if>" +
            "<if test='endTime != null'> AND r.submit_time &lt; #{endTime}</if>" +
            "</where>" +
            "ORDER BY ${orderBy} ${orderDir}, i.item_id ASC" +
            "</script>")
    List<Map<String, Object>> queryItems(@Param("productType") String productType,
                                         @Param("keyword") String keyword,
                                         @Param("startTime") String startTime,
                                         @Param("endTime") String endTime,
                                         @Param("orderBy") String orderBy,
                                         @Param("orderDir") String orderDir);

    /**
     * 统计区间内各提交人的提交次数（对应 demo 的「提交人排行」卡片）。
     *
     * <p>周期区间由 Service 在 Java 侧算好后传入，SQL 只负责区间内分组统计，
     * 避免使用任一数据库特有的日期函数。</p>
     *
     * <p>员工或部门缺失时用 {@code LEFT JOIN} 兜底：姓名回退为工号，部门留空，
     * 保证有过提交记录的工号不会因为资料缺失而从排行里消失。</p>
     *
     * <p>按产品类型筛选时才 JOIN {@code insp_item} —— 提交记录本身不带产品类型，
     * 不加筛选时不做这个 JOIN，避免巡检项被删除后其提交记录一并被过滤掉。</p>
     *
     * @param start       区间下界（yyyy-MM-dd HH:mm:ss，闭区间）
     * @param end         区间上界（yyyy-MM-dd HH:mm:ss，开区间）
     * @param productType 产品类型筛选；为 null 表示不筛选
     * @return 每个提交人一行，含 emp_no / emp_name / dept_name / cnt，按 cnt 降序
     */
    @Select("<script>" +
            "SELECT r.emp_no AS emp_no, " +
            "COALESCE(e.emp_name, r.emp_no) AS emp_name, " +
            "d.dept_name AS dept_name, " +
            "COUNT(*) AS cnt " +
            "FROM insp_submit_record r " +
            "LEFT JOIN employee e ON e.emp_no = r.emp_no " +
            "LEFT JOIN department d ON d.dept_id = e.dept_id " +
            "<if test='productType != null'>JOIN insp_item i ON i.item_id = r.item_id </if>" +
            "WHERE r.submit_time &gt;= #{start} AND r.submit_time &lt; #{end} " +
            "<if test='productType != null'>AND i.product_type = #{productType} </if>" +
            "GROUP BY r.emp_no, COALESCE(e.emp_name, r.emp_no), d.dept_name " +
            "ORDER BY cnt DESC, r.emp_no ASC" +
            "</script>")
    List<Map<String, Object>> topSubmitters(@Param("start") String start,
                                            @Param("end") String end,
                                            @Param("productType") String productType);

    /**
     * All departments (flat), used by the service to rebuild the 1..6 level path in Java
     * so that no recursive CTE is needed in SQL.
     *
     * @return rows of dept_id / parent_id / dept_name / dept_level
     */
    @Select("SELECT dept_id, parent_id, dept_name, dept_level FROM department")
    List<Map<String, Object>> findAllDepartments();
}
