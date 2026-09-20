package com.inspectstats.mapper;

import com.inspectstats.entity.InspectGenerationRecord;
import org.apache.ibatis.annotations.*;

/**
 * 巡检生成记录 Mapper（MyBatis，注解式 SQL）。
 *
 * <p>本接口只服务上报链路（{@code POST /api/v1/inspect/report} 与 {@code /report/batch}）：
 * 写入一条记录，以及按 {@code request_id} 回查以支撑幂等兜底。</p>
 *
 * <p>原先的区间统计、趋势、排行、明细查询等方法随 V1 统计接口一并移除；
 * 运营看板的统计改由 {@link InspectItemMapper} 基于「巡检项」模型提供。</p>
 */
@Mapper
public interface InspectGenerationRecordMapper {

    /**
     * 插入一条巡检生成记录。
     *
     * <p>自增主键 {@code id} 由数据库生成并回填到入参对象（{@code useGeneratedKeys}）。
     * {@code track_id} 与 {@code request_id} 上建有唯一约束，重复插入会抛约束异常
     * （SQLite 驱动下为 {@code UncategorizedSQLException}），由
     * {@code InspectReportService} 捕获后走幂等兜底。</p>
     *
     * @param record 待写入记录；{@code user_id}、{@code department}、{@code pdu}、
     *               {@code inspect_type}、{@code inspect_target}、{@code category}、
     *               {@code omrp_address}、{@code responsibility_area}、{@code client_id}、
     *               {@code generated_at}、{@code recorded_at} 在表中为 NOT NULL，不能传 null
     * @return 受影响行数，成功为 1
     */
    @Insert("INSERT INTO inspect_generation_records (track_id, inspect_id, request_id, " +
            "user_id, user_name, team, department, pdu, inspect_type, inspect_target, " +
            "target_friendly_name, category, omrp_address, responsibility_area, parameters, " +
            "template_name, template_version, cli_version, client_id, source_ip, hostname, " +
            "code_lines, generated_at, recorded_at) " +
            "VALUES (#{trackId}, #{inspectId}, #{requestId}, " +
            "#{userId}, #{userName}, #{team}, #{department}, #{pdu}, #{inspectType}, #{inspectTarget}, " +
            "#{targetFriendlyName}, #{category}, #{omrpAddress}, #{responsibilityArea}, #{parameters}, " +
            "#{templateName}, #{templateVersion}, #{cliVersion}, #{clientId}, #{sourceIp}, #{hostname}, " +
            "#{codeLines}, #{generatedAt}, #{recordedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(InspectGenerationRecord record);

    /**
     * 按请求 ID 查询记录，是幂等兜底的关键查询。
     *
     * <p>当插入因 {@code request_id} 唯一约束失败时，用本方法回查首次上报的结果，
     * 原样返回其 {@code track_id} 并标记为重复。</p>
     *
     * <p>列名到属性的映射依赖 {@code map-underscore-to-camel-case: true}（下划线转驼峰），
     * 因此这里不需要显式 {@code @Results}。</p>
     *
     * @param requestId 客户端上报的请求 ID，全局唯一
     * @return 命中记录；不存在时返回 {@code null}
     */
    @Select("SELECT * FROM inspect_generation_records WHERE request_id = #{requestId}")
    InspectGenerationRecord findByRequestId(String requestId);
}
