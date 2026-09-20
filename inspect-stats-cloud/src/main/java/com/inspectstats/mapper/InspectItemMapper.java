package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * Inspection item Mapper (MyBatis, annotation SQL only).
 *
 * <p>Aggregation queries return {@code List<Map<String,Object>>} accessed by column alias,
 * matching the convention already used by {@code InspectGenerationRecordMapper}.</p>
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
     * Total / active item counts and total code lines.
     *
     * @return single row with total_items, active_items, total_code_lines
     */
    @Select("SELECT COUNT(*) AS total_items, " +
            "COALESCE(SUM(CASE WHEN is_active = 1 THEN 1 ELSE 0 END), 0) AS active_items, " +
            "COALESCE(SUM(code_lines), 0) AS total_code_lines " +
            "FROM insp_item")
    Map<String, Object> kpiTotals();

    /**
     * Distinct product type count.
     *
     * @return single row with cnt
     */
    @Select("SELECT COUNT(DISTINCT product_type) AS cnt FROM insp_item " +
            "WHERE product_type IS NOT NULL AND product_type <> ''")
    Map<String, Object> countProductTypes();

    /**
     * Distinct departments covered by item submitters.
     *
     * @return single row with cnt
     */
    @Select("SELECT COUNT(DISTINCT e.dept_id) AS cnt " +
            "FROM insp_submit_record r " +
            "JOIN employee e ON e.emp_no = r.emp_no " +
            "WHERE e.dept_id IS NOT NULL AND e.dept_id <> ''")
    Map<String, Object> countDepartments();

    // ---- 图表数据 ----

    /**
     * Item count grouped by product type.
     *
     * @return rows of name / cnt
     */
    @Select("SELECT COALESCE(product_type, '未分类') AS name, COUNT(*) AS cnt " +
            "FROM insp_item " +
            "GROUP BY COALESCE(product_type, '未分类') " +
            "ORDER BY cnt DESC")
    List<Map<String, Object>> statsByProductType();

    /**
     * Item count grouped by the latest submitter's department.
     *
     * @return rows of name / cnt
     */
    @Select("SELECT d.dept_name AS name, COUNT(DISTINCT r.item_id) AS cnt " +
            "FROM insp_submit_record r " +
            "JOIN employee e ON e.emp_no = r.emp_no " +
            "JOIN department d ON d.dept_id = e.dept_id " +
            "GROUP BY d.dept_name " +
            "ORDER BY cnt DESC")
    List<Map<String, Object>> statsByDepartment();

    /**
     * Item count grouped by module.
     *
     * @return rows of name / cnt
     */
    @Select("SELECT COALESCE(m.module_name, '未分类') AS name, COUNT(*) AS cnt " +
            "FROM insp_item i " +
            "LEFT JOIN insp_module m ON m.module_code = i.module_code " +
            "GROUP BY COALESCE(m.module_name, '未分类') " +
            "ORDER BY cnt DESC")
    List<Map<String, Object>> statsByModule();

    /**
     * Item count grouped by version code.
     *
     * @return rows of name / cnt
     */
    @Select("SELECT version_code AS name, COUNT(*) AS cnt " +
            "FROM insp_item_version " +
            "GROUP BY version_code " +
            "ORDER BY cnt DESC")
    List<Map<String, Object>> statsByVersion();

    /**
     * Daily submit counts inside a range.
     *
     * @param start inclusive lower bound (yyyy-MM-dd HH:mm:ss)
     * @param end   exclusive upper bound (yyyy-MM-dd HH:mm:ss)
     * @return rows of d (yyyy-MM-dd) / cnt
     */
    @Select("SELECT SUBSTR(CAST(submit_time AS TEXT), 1, 10) AS d, COUNT(*) AS cnt " +
            "FROM insp_submit_record " +
            "WHERE submit_time >= #{start} AND submit_time < #{end} " +
            "GROUP BY SUBSTR(CAST(submit_time AS TEXT), 1, 10) " +
            "ORDER BY d")
    List<Map<String, Object>> dailyUpdates(@Param("start") String start, @Param("end") String end);

    /**
     * Monthly submit counts inside a range; the service folds months into quarters
     * because quarter extraction differs between SQLite and PostgreSQL.
     *
     * @param start inclusive lower bound (yyyy-MM-dd HH:mm:ss)
     * @param end   exclusive upper bound (yyyy-MM-dd HH:mm:ss)
     * @return rows of ym (yyyy-MM) / added (新增条数) / active_cnt (去重巡检项数)
     */
    @Select("SELECT SUBSTR(CAST(submit_time AS TEXT), 1, 7) AS ym, " +
            "SUM(CASE WHEN submit_type = '新增' THEN 1 ELSE 0 END) AS added, " +
            "COUNT(DISTINCT item_id) AS active_cnt " +
            "FROM insp_submit_record " +
            "WHERE submit_time >= #{start} AND submit_time < #{end} " +
            "GROUP BY SUBSTR(CAST(submit_time AS TEXT), 1, 7) " +
            "ORDER BY ym")
    List<Map<String, Object>> monthlyUpdates(@Param("start") String start, @Param("end") String end);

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
            "SELECT i.item_id, i.module_code, m.module_name, i.item_name_cn, i.item_name_en, " +
            "i.check_category, i.item_category, i.version_range, i.product_model, i.product_type, " +
            "i.omrp_link, i.is_push, i.onnet_cost_seconds, i.code_lines, i.is_active, " +
            "r.submit_time, e.emp_no, e.emp_name, d.dept_id, d.dept_name " +
            "FROM insp_item i " +
            "LEFT JOIN insp_module m ON m.module_code = i.module_code " +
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
            "OR LOWER(COALESCE(i.product_type, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.check_category, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(i.item_category, '')) LIKE #{keyword} " +
            "OR LOWER(COALESCE(m.module_name, '')) LIKE #{keyword} " +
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
     * All departments (flat), used by the service to rebuild the 1..6 level path in Java
     * so that no recursive CTE is needed in SQL.
     *
     * @return rows of dept_id / parent_id / dept_name / dept_level
     */
    @Select("SELECT dept_id, parent_id, dept_name, dept_level FROM department")
    List<Map<String, Object>> findAllDepartments();
}
