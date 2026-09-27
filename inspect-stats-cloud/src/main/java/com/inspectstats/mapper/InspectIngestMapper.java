package com.inspectstats.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 上报数据入库 Mapper（MyBatis，注解式 SQL）。
 *
 * <p><b>职责已收窄为只写 {@code insp_submit_record} 一张表。</b> 按整体数据逻辑：</p>
 * <ul>
 *   <li><b>员工</b>（姓名、部门）由 {@code EmployeeSyncService} 按工号补全，
 *       见 {@link EmployeeMapper} —— 上报报文只带工号，不负责员工建档</li>
 *   <li><b>巡检项</b>（基本信息、模块、产品类型、版本号）由内置主数据 +
 *       每日刷新任务维护，见 {@code InspectItemMasterService} —— 上报不负责建巡检项</li>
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
     * 追加一条提交记录，是「最新更新的巡检项」「每日更新」「季度统计」的数据来源。
     *
     * <p>主键 {@code submit_id} 由数据库生成，不在此显式写入。</p>
     *
     * @param itemId      检查项ID
     * @param empNo       提交人工号
     * @param omrpLink    上报携带的 OMRP 链接，按原值留痕
     * @param versionCode 提交时对应的模板版本
     * @param submitType  提交类型：新增 / 更新
     * @param submitTime  提交时间（yyyy-MM-dd HH:mm:ss），取报文的 generated_at
     * @param remark      备注，写入上报的 X-Request-ID 以支撑幂等判重
     * @return 受影响行数，成功为 1
     */
    @Insert("INSERT INTO insp_submit_record (item_id, emp_no, omrp_link, version_code, submit_type, submit_time, remark) " +
            "VALUES (#{itemId}, #{empNo}, #{omrpLink}, #{versionCode}, #{submitType}, #{submitTime}, #{remark})")
    int insertSubmitRecord(@Param("itemId") String itemId,
                           @Param("empNo") String empNo,
                           @Param("omrpLink") String omrpLink,
                           @Param("versionCode") String versionCode,
                           @Param("submitType") String submitType,
                           @Param("submitTime") String submitTime,
                           @Param("remark") String remark);
}
