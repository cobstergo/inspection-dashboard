package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 上报数据入库 Mapper（MyBatis，注解式 SQL）。
 *
 * <p><b>职责已收窄为只写 {@code insp_submit_record}</b>（外加维护 {@code insp_item} 的
 * 占位记录与所属部门）。按整体数据逻辑：</p>
 * <ul>
 *   <li><b>员工</b>（姓名、部门）由 {@code EmployeeSyncService} 按工号补全，
 *       见 {@link EmployeeMapper} —— 上报报文只带工号，不负责员工建档</li>
 *   <li><b>巡检项</b>（基本信息、产品类型、版本号）由内置主数据 +
 *       每日刷新任务维护，见 {@code InspectItemMasterService} —— 上报不负责维护目录，
 *       但会让未登记的巡检项以占位形式出现，避免上报了却看不到</li>
 *   <li><b>巡检项所属部门</b>由上报顺带写入：上报人的部门就是该巡检项的所属部门，
 *       以最后一次上报为准（见 {@link #updateItemDepartment(ItemDepartmentParam)}）</li>
 * </ul>
 *
 * <p>因此上报只需落一条提交记录；员工与巡检项资料缺失时看板会归入「未分类」，
 * 但不会导致上报失败。</p>
 */
@Mapper
public interface InspectIngestMapper {
    /**
     * 判断同一 X-Request-ID 是否已入库，用于幂等。
     *
     * <p>{@code insp_submit_record} 没有独立的 request_id 列，因此把上报的
     * X-Request-ID 写入 {@code remark} 并以此判重。</p>
     *
     * @param requestId 上报请求 ID
     * @return 大于 0 表示该请求已受理过
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record WHERE remark = #{requestId}")
    int countSubmitByRequestId(@Param("requestId") String requestId);

    /**
     * 判断该巡检项此前是否已被提交过，用于区分本次是「新增」还是「更新」。
     *
     * <p>口径是「该巡检项的**首次提交**记为新增」—— 因为巡检项主数据是内置的，
     * 不能再用「巡检项是否存在」来判断。这个口径同时支撑看板「季度巡检项统计」里
     * {@code submit_type = '新增'} 的计数。</p>
     *
     * @param itemId 检查项ID
     * @return 已有的提交记录条数；0 表示这是首次提交
     */
    @Select("SELECT COUNT(*) FROM insp_submit_record WHERE item_id = #{itemId}")
    int countSubmitByItem(@Param("itemId") String itemId);

    /**
     * 判断该巡检项是否已在巡检项目录中。
     *
     * <p>目录是内置主数据（{@code inspect-item-master.sql} 或人工维护），
     * 上报本身**不负责**建立巡检项 —— 但上报了目录里没有的巡检项时，
     * 需要登记一条占位记录，否则该巡检项不会出现在看板明细里。</p>
     *
     * @param itemId 检查项ID
     * @return 1 表示目录中已有
     */
    @Select("SELECT COUNT(*) FROM insp_item WHERE item_id = #{itemId}")
    int countItem(@Param("itemId") String itemId);

    /**
     * 为目录中不存在的巡检项登记一条**占位记录**。
     *
     * <p>只写上报确实带来的信息（名称、版本、OMRP 链接）以及上报人的部门，其余留空；
     * 产品类型等需要人工/主数据补全，看板会先归入「未分类」。
     * {@code status} 由调用方传入（{@code InspectVocabulary.ITEM_STATUS_UNREGISTERED}），
     * 便于事后挑出来补全：</p>
     *
     * <pre>SELECT * FROM insp_item WHERE status = 'unregistered';</pre>
     *
     * <p>{@code ON CONFLICT DO NOTHING}：目录里已有该巡检项时**绝不覆盖**，
     * 占位只是兜底，永远不会盖掉主数据里维护好的字段。</p>
     *
     * @param placeholder 占位记录，字段含义见 {@link PlaceholderItemParam}
     * @return 受影响行数；目录中已有该巡检项时为 0
     */
    @Insert("INSERT INTO insp_item (item_id, dept_id, dept_name, item_name_cn, item_name_en, check_category, "
            + "item_category, version_range, version_code, product_model, product_type, omrp_link, is_push, "
            + "onnet_cost_seconds, code_lines, is_active, status, created_time, updated_time) "
            + "VALUES (#{itemId}, #{deptId}, #{deptName}, #{itemNameCn}, NULL, NULL, "
            + "NULL, NULL, #{versionCode}, NULL, NULL, #{omrpLink}, 0, "
            + "NULL, 0, 1, #{status}, #{now}, #{now}) "
            + "ON CONFLICT (item_id) DO NOTHING")
    int insertPlaceholderItem(PlaceholderItemParam placeholder);

    /**
     * 用本次上报人的部门覆盖巡检项的所属部门。
     *
     * <p><b>口径：以最后一次上报人的部门为准。</b> 巡检项的所属部门不是人工维护的字段，
     * 而是「谁上报过它、那个人属于哪个部门」的结果，因此这里直接覆盖，不做冲突判断。</p>
     *
     * <p>调用方只在确实拿到部门名称时才调用本方法 —— {@code dept_name} 为空的 UPDATE
     * 会把已有的部门抹掉，那不是「以最后一次上报为准」，而是丢数据。</p>
     *
     * @param item 巡检项ID与新的所属部门，字段含义见 {@link ItemDepartmentParam}
     * @return 受影响行数；巡检项不存在时为 0
     */
    @Update("UPDATE insp_item SET dept_id = #{deptId}, dept_name = #{deptName} WHERE item_id = #{itemId}")
    int updateItemDepartment(ItemDepartmentParam item);

    /**
     * 追加一条提交记录，是「最新更新的巡检项」「每日更新」「季度统计」的数据来源。
     *
     * <p>主键 {@code submit_id} 由数据库生成，不在此显式写入。</p>
     *
     * @param record 提交记录，字段含义见 {@link SubmitRecordParam}
     * @return 受影响行数，成功为 1
     */
    @Insert(
            "INSERT INTO insp_submit_record (item_id, emp_no, omrp_link, version_code, submit_type, submit_time, remark) "
                    + "VALUES (#{itemId}, #{empNo}, #{omrpLink}, #{versionCode}, #{submitType}, #{submitTime}, #{remark})")
    int insertSubmitRecord(SubmitRecordParam record);

    /**
     * 删除早于指定时刻的提交记录（历史数据保留策略）。
     *
     * <p><b>只删 {@code insp_submit_record}</b>：它是唯一随时间无限增长的表。
     * 巡检项目录、员工、部门都是主数据，{@code op_report} 每个统计期间只有一行。</p>
     *
     * <p>比较用字符串：{@code submit_time} 在 SQLite 里是 TEXT（UTC，字典序即时间序）、
     * 在 PostgreSQL 里是 TIMESTAMP（字面量隐式转换），同一句 SQL 两种库都对。</p>
     *
     * @param boundary 上界（yyyy-MM-dd HH:mm:ss，UTC），早于该时刻的记录会被删除
     * @return 删除行数
     */
    @Delete("DELETE FROM insp_submit_record WHERE submit_time < #{boundary}")
    int deleteSubmitRecordsBefore(@Param("boundary") String boundary);

    /**
     * {@code insp_item} 占位记录的一次写入。
     *
     * @param itemId      检查项ID
     * @param deptId      所属部门编码（取上报人的部门），可为 null
     * @param deptName    所属部门名称（取上报人的部门），可为 null
     * @param itemNameCn  名称，取报文的 target_friendly_name，缺省回退 target，再回退 itemId
     * @param versionCode 本次上报的模板版本
     * @param omrpLink    上报携带的 OMRP 链接
     * @param status      占位记录的巡检项状态，取值见 {@code InspectVocabulary}
     * @param now         当前时间（yyyy-MM-dd HH:mm:ss，UTC）
     */
    record PlaceholderItemParam(
            String itemId,
            String deptId,
            String deptName,
            String itemNameCn,
            String versionCode,
            String omrpLink,
            String status,
            String now) {}

    /**
     * 巡检项所属部门的一次更新。
     *
     * @param itemId   检查项ID
     * @param deptId   所属部门编码（取上报人的部门），可为 null
     * @param deptName 所属部门名称（取上报人的部门），调用方保证非空白
     */
    record ItemDepartmentParam(String itemId, String deptId, String deptName) {}

    /**
     * {@code insp_submit_record} 的一条待写入记录。
     *
     * @param itemId      检查项ID
     * @param empNo       提交人工号
     * @param omrpLink    上报携带的 OMRP 链接，按原值留痕
     * @param versionCode 提交时对应的模板版本
     * @param submitType  提交类型：新增 / 更新
     * @param submitTime  提交时间（yyyy-MM-dd HH:mm:ss，UTC），取报文的 generated_at
     * @param remark      备注，写入上报的 X-Request-ID 以支撑幂等判重
     */
    record SubmitRecordParam(
            String itemId,
            String empNo,
            String omrpLink,
            String versionCode,
            String submitType,
            String submitTime,
            String remark) {}
}
