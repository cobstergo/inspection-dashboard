package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 上报数据入库 Mapper（MyBatis，注解式 SQL）。
 *
 * <p>配合 {@link InspectItemMapper} 的「读」职责，本接口负责看板数据模型的「写」：
 * 把端上上报的巡检结果落到 {@code employee} / {@code insp_item} / {@code insp_item_version} /
 * {@code insp_submit_record} 四张表。</p>
 *
 * <p>UPSERT 统一使用 {@code INSERT ... ON CONFLICT ... DO UPDATE/DO NOTHING}，
 * 该语法在 SQLite 3.24+ 与 PostgreSQL 9.5+ 上均可执行，因此不需要方言分支。</p>
 */
@Mapper
public interface InspectIngestMapper {

    /**
     * 判断巡检项是否已存在，用于区分本次提交是「新增」还是「更新」。
     *
     * @param itemId 检查项ID
     * @return 1 表示已存在，0 表示首次出现
     */
    @Select("SELECT COUNT(*) FROM insp_item WHERE item_id = #{itemId}")
    int countItem(@Param("itemId") String itemId);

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
     * 确保提交人存在于员工表；已存在则不做任何修改。
     *
     * <p>上报报文只携带 {@code user_id}，没有姓名与部门，因此 {@code emp_name} 直接用
     * {@code user_id} 占位，{@code dept_id} 留空；DO NOTHING 保证不会覆盖看板里
     * 已有的真实员工资料。</p>
     *
     * @param empNo       工号（取上报的 user_id）
     * @param empName     姓名占位值
     * @param createdTime 建档时间（yyyy-MM-dd HH:mm:ss）
     * @return 受影响行数；已存在时为 0
     */
    @Insert("INSERT INTO employee (emp_no, emp_name, dept_id, email, status, created_time) " +
            "VALUES (#{empNo}, #{empName}, NULL, NULL, 'active', #{createdTime}) " +
            "ON CONFLICT (emp_no) DO NOTHING")
    int upsertEmployee(@Param("empNo") String empNo,
                       @Param("empName") String empName,
                       @Param("createdTime") String createdTime);

    /**
     * 新增或更新巡检项主记录。
     *
     * <p>上报报文未携带的字段（模块、产品类型、产品型号、现网耗时、是否推送等）留空，
     * 看板侧会归入「未分类」。已存在时只更新上报确实带来的字段，不会清空看板里
     * 人工维护过的其它列。</p>
     *
     * @param itemId        检查项ID
     * @param itemNameCn    检查项中文名，取 target_friendly_name，缺省回退 target
     * @param checkCategory 检查分类，取上报的 category
     * @param versionRange  版本范围，取模板版本
     * @param omrpLink      OMRP 链接
     * @param codeLines     代码行数
     * @param now           当前时间（yyyy-MM-dd HH:mm:ss）
     * @return 受影响行数
     */
    @Insert("INSERT INTO insp_item (item_id, module_code, item_name_cn, item_name_en, check_category, " +
            "item_category, version_range, product_model, product_type, omrp_link, is_push, " +
            "onnet_cost_seconds, code_lines, is_active, status, created_time, updated_time) " +
            "VALUES (#{itemId}, NULL, #{itemNameCn}, NULL, #{checkCategory}, " +
            "NULL, #{versionRange}, NULL, NULL, #{omrpLink}, 0, " +
            "NULL, #{codeLines}, 1, 'active', #{now}, #{now}) " +
            "ON CONFLICT (item_id) DO UPDATE SET " +
            "item_name_cn = excluded.item_name_cn, " +
            "check_category = excluded.check_category, " +
            "version_range = excluded.version_range, " +
            "omrp_link = excluded.omrp_link, " +
            "code_lines = excluded.code_lines, " +
            "updated_time = excluded.updated_time")
    int upsertItem(@Param("itemId") String itemId,
                   @Param("itemNameCn") String itemNameCn,
                   @Param("checkCategory") String checkCategory,
                   @Param("versionRange") String versionRange,
                   @Param("omrpLink") String omrpLink,
                   @Param("codeLines") int codeLines,
                   @Param("now") String now);

    /**
     * 新增或更新巡检项版本记录。
     *
     * <p>冲突目标是 {@code (item_id, version_code)} 上的唯一约束 {@code uk_item_version}。</p>
     *
     * @param itemId      检查项ID
     * @param versionCode 版本号；报文缺省时由调用方填占位值以保证非空
     * @param codeLines   该版本代码行数
     * @param now         当前时间（yyyy-MM-dd HH:mm:ss）
     * @return 受影响行数
     */
    @Insert("INSERT INTO insp_item_version (item_id, version_code, code_lines, onnet_cost_seconds, " +
            "effective_time, created_time) " +
            "VALUES (#{itemId}, #{versionCode}, #{codeLines}, NULL, #{now}, #{now}) " +
            "ON CONFLICT (item_id, version_code) DO UPDATE SET " +
            "code_lines = excluded.code_lines, " +
            "created_time = excluded.created_time")
    int upsertVersion(@Param("itemId") String itemId,
                      @Param("versionCode") String versionCode,
                      @Param("codeLines") int codeLines,
                      @Param("now") String now);

    /**
     * 追加一条提交记录，是「最新更新的巡检项」「每日更新」「季度统计」的数据来源。
     *
     * <p>主键 {@code submit_id} 由数据库生成，不在此显式写入。</p>
     *
     * @param itemId      检查项ID
     * @param empNo       提交人工号
     * @param versionCode 提交时对应版本
     * @param submitType  提交类型：新增 / 更新
     * @param submitTime  提交时间（yyyy-MM-dd HH:mm:ss），取报文的 generated_at
     * @param remark      备注，写入上报的 X-Request-ID 以支撑幂等判重
     * @return 受影响行数，成功为 1
     */
    @Insert("INSERT INTO insp_submit_record (item_id, emp_no, version_code, submit_type, submit_time, remark) " +
            "VALUES (#{itemId}, #{empNo}, #{versionCode}, #{submitType}, #{submitTime}, #{remark})")
    int insertSubmitRecord(@Param("itemId") String itemId,
                           @Param("empNo") String empNo,
                           @Param("versionCode") String versionCode,
                           @Param("submitType") String submitType,
                           @Param("submitTime") String submitTime,
                           @Param("remark") String remark);
}
