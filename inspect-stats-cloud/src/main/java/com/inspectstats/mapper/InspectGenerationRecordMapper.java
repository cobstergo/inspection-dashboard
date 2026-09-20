package com.inspectstats.mapper;

import com.inspectstats.entity.InspectGenerationRecord;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Inspection generation record Mapper (MyBatis).
 * Aggregation queries return List<Map<String,Object>> uniformly, accessed via column aliases.
 */
@Mapper
public interface InspectGenerationRecordMapper {

    // ---- Basic CRUD ----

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
     * 按追踪 ID 查询记录。
     *
     * <p>{@code track_id} 由服务端生成（形如 {@code trk-yyyyMMdd-xxxxxxxx}），全局唯一，
     * 可作为上报回执的对外标识。</p>
     *
     * @param trackId 追踪 ID
     * @return 命中记录；不存在时返回 {@code null}
     */
    @Select("SELECT * FROM inspect_generation_records WHERE track_id = #{trackId}")
    @Results(id = "igrResult", value = {
        @Result(property = "trackId", column = "track_id"),
        @Result(property = "inspectId", column = "inspect_id"),
        @Result(property = "requestId", column = "request_id"),
        @Result(property = "userId", column = "user_id"),
        @Result(property = "userName", column = "user_name"),
        @Result(property = "targetFriendlyName", column = "target_friendly_name"),
        @Result(property = "inspectType", column = "inspect_type"),
        @Result(property = "inspectTarget", column = "inspect_target"),
        @Result(property = "omrpAddress", column = "omrp_address"),
        @Result(property = "responsibilityArea", column = "responsibility_area"),
        @Result(property = "templateName", column = "template_name"),
        @Result(property = "templateVersion", column = "template_version"),
        @Result(property = "cliVersion", column = "cli_version"),
        @Result(property = "clientId", column = "client_id"),
        @Result(property = "sourceIp", column = "source_ip"),
        @Result(property = "codeLines", column = "code_lines"),
        @Result(property = "generatedAt", column = "generated_at"),
        @Result(property = "recordedAt", column = "recorded_at")
    })
    InspectGenerationRecord findByTrackId(String trackId);

    /**
     * 按请求 ID 查询记录，是幂等兜底的关键查询。
     *
     * <p>当插入因 {@code request_id} 唯一约束失败时，用本方法回查首次上报的结果，
     * 原样返回其 {@code track_id} 并标记为重复。</p>
     *
     * @param requestId 客户端上报的请求 ID，全局唯一
     * @return 命中记录；不存在时返回 {@code null}
     */
    @Select("SELECT * FROM inspect_generation_records WHERE request_id = #{requestId}")
    InspectGenerationRecord findByRequestId(String requestId);

    /**
     * 判断请求 ID 是否已被受理。
     *
     * <p>直接在数据库侧计算 {@code COUNT(*) > 0}，比先查询整行再判空更轻量。</p>
     *
     * @param requestId 客户端上报的请求 ID
     * @return 已存在返回 {@code true}，否则 {@code false}
     */
    @Select("SELECT COUNT(*) > 0 FROM inspect_generation_records WHERE request_id = #{requestId}")
    boolean existsByRequestId(String requestId);

    // ---- Stats queries (all return List<Map<String,Object>>) ----

    /**
     * 统计区间内的生成次数与代码行数总量。
     *
     * <p>代码行数用 {@code COALESCE(SUM(...), 0)} 兜底，区间内无数据时返回 0 而非 null。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 单行结果，别名 {@code cnt}（生成次数）、{@code total_lines}（代码总行数）
     */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    List<Map<String, Object>> totalStats(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按检查分类统计区间内的生成次数。
     *
     * <p>分组列为 {@code category}（基础设施 / 应用 / 数据库等大类），未做空值归并，
     * {@code category} 为 NULL 时会单独成组。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code category} 与 {@code cnt}；无数据时返回空列表
     */
    @Select("SELECT category, COUNT(*) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY category")
    List<Map<String, Object>> countByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按用户统计生成次数排行。
     *
     * <p>{@code user_name}、{@code team} 一并参与 GROUP BY，因此同一工号在历史姓名或团队
     * 发生变化时会被拆成多行。结果已按生成次数倒序，调用方取前 N 行即为排行。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code user_id}、{@code user_name}、{@code team}、{@code cnt}（次数）、
     *         {@code last_at}（该用户区间内最近一次生成时间）
     */
    @Select("SELECT user_id, user_name, team, COUNT(*) AS cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY user_id, user_name, team ORDER BY cnt DESC")
    List<Map<String, Object>> rankingByUser(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按巡检类型 + 检查分类统计生成次数与去重用户数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code inspect_type}、{@code category}、{@code cnt}（次数）、
     *         {@code user_cnt}（去重用户数）；已按 {@code cnt} 倒序
     */
    @Select("SELECT inspect_type, category, COUNT(*) AS cnt, COUNT(DISTINCT user_id) AS user_cnt " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY inspect_type, category ORDER BY cnt DESC")
    List<Map<String, Object>> statsByType(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按 OMRP 实例统计生成情况。
     *
     * <p>以 {@code omrp_address} 原值作为实例标识，未做协议、端口、大小写归一化，
     * 同一实例的不同写法会被当成不同实例分别统计。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code omrp_address}、{@code cnt}、{@code total_lines}、
     *         {@code user_cnt}、{@code last_at}；已按 {@code cnt} 倒序
     */
    @Select("SELECT omrp_address, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY omrp_address ORDER BY cnt DESC")
    List<Map<String, Object>> statsByOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按部门统计生成情况。
     *
     * <p>部门取记录上的冗余列 {@code department}（上报时写入的字符串），不做部门树层级归并。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code name}（部门名）、{@code cnt}、{@code total_lines}、
     *         {@code user_cnt}、{@code last_at}；已按 {@code cnt} 倒序
     */
    @Select("SELECT department AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY department ORDER BY cnt DESC")
    List<Map<String, Object>> statsByDepartment(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按 PDU 统计生成情况，口径与 {@link #statsByDepartment} 相同，仅分组列换成 {@code pdu}。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code name}（PDU 名）、{@code cnt}、{@code total_lines}、
     *         {@code user_cnt}、{@code last_at}；已按 {@code cnt} 倒序
     */
    @Select("SELECT pdu AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY pdu ORDER BY cnt DESC")
    List<Map<String, Object>> statsByPdu(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按责任田统计生成情况，分组列为 {@code responsibility_area}。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code name}（责任田）、{@code cnt}、{@code total_lines}、
     *         {@code user_cnt}、{@code last_at}；已按 {@code cnt} 倒序
     */
    @Select("SELECT responsibility_area AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY responsibility_area ORDER BY cnt DESC")
    List<Map<String, Object>> statsByResponsibility(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按团队统计生成情况，分组列为 {@code team}。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code name}（团队名）、{@code cnt}、{@code total_lines}、
     *         {@code user_cnt}、{@code last_at}；已按 {@code cnt} 倒序
     */
    @Select("SELECT team AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY team ORDER BY cnt DESC")
    List<Map<String, Object>> statsByTeam(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 按天统计生成次数与去重用户数，用于趋势图。
     *
     * <p>{@code DATE(generated_at)} 在数据库侧把时间戳截断到日期。只返回确实有记录的日期，
     * 区间内没有数据的日期不会出现在结果中，需要连续曲线时由调用方按日期补 0。已按日期升序。</p>
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 每行含 {@code dt}（日期）、{@code cnt}（次数）、{@code user_cnt}（去重用户数）
     */
    @Select("SELECT DATE(generated_at) AS dt, COUNT(*) AS cnt, COUNT(DISTINCT user_id) AS user_cnt " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY dt ORDER BY dt")
    List<Map<String, Object>> trendByDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 明细查询：时间区间 + 可选维度过滤，返回完整记录并已按生成时间倒序。
     *
     * <p>四个过滤条件均可选，为 {@code null} 时该条件不参与 SQL（MyBatis 动态 {@code <if>}）。
     * 本方法不分页，分页由调用方在内存中完成，以规避 SQLite 与 PostgreSQL 的分页方言差异。</p>
     *
     * @param start    统计起始时间（闭区间下界）
     * @param end      统计结束时间（闭区间上界）
     * @param userId   按用户工号过滤，可为 null 表示不限
     * @param type     按巡检类型过滤，可为 null 表示不限
     * @param category 按检查分类过滤，可为 null 表示不限
     * @param team     按团队过滤，可为 null 表示不限
     * @return 命中的完整记录列表；无数据时返回空列表
     */
    @Select("<script>" +
            "SELECT * FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "<if test='userId != null'> AND user_id = #{userId}</if>" +
            "<if test='type != null'> AND inspect_type = #{type}</if>" +
            "<if test='category != null'> AND category = #{category}</if>" +
            "<if test='team != null'> AND team = #{team}</if>" +
            " ORDER BY generated_at DESC" +
            "</script>")
    List<InspectGenerationRecord> detailQuery(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                               @Param("userId") String userId, @Param("type") String type,
                               @Param("category") String category, @Param("team") String team);

    /**
     * 统计区间内的去重用户数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 去重用户数；返回类型为包装类 {@code Long}，调用方取值前建议判空
     */
    @Select("SELECT COUNT(DISTINCT user_id) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctUsers(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 统计区间内的去重团队数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 去重团队数；返回类型为包装类 {@code Long}
     */
    @Select("SELECT COUNT(DISTINCT team) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctTeams(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 统计区间内的去重部门数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 去重部门数；返回类型为包装类 {@code Long}
     */
    @Select("SELECT COUNT(DISTINCT department) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctDepartments(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 统计区间内的去重 PDU 数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 去重 PDU 数；返回类型为包装类 {@code Long}
     */
    @Select("SELECT COUNT(DISTINCT pdu) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctPdus(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 统计区间内出现过的去重 OMRP 实例数。
     *
     * @param start 统计起始时间（闭区间下界）
     * @param end   统计结束时间（闭区间上界）
     * @return 去重 OMRP 实例数；返回类型为包装类 {@code Long}
     */
    @Select("SELECT COUNT(DISTINCT omrp_address) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 统计某用户使用最多的巡检类型，用于展示「常用类型」。
     *
     * <p>不限时间范围，覆盖该用户全部历史记录。已按使用次数倒序，调用方取首行即为最常用类型。</p>
     *
     * @param userId 用户工号
     * @return 每行含 {@code inspect_type} 与 {@code cnt}；该用户无记录时返回空列表
     */
    @Select("SELECT inspect_type, COUNT(*) AS cnt FROM inspect_generation_records " +
            "WHERE user_id = #{userId} GROUP BY inspect_type ORDER BY cnt DESC")
    List<Map<String, Object>> favoriteTypeByUser(@Param("userId") String userId);
}
