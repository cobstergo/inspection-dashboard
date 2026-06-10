package com.inspectstats.mapper;

import com.inspectstats.entity.InspectGenerationRecord;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 巡检生成记录 Mapper (MyBatis)。
 */
@Mapper
public interface InspectGenerationRecordMapper {

    // ---- 基本 CRUD ----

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

    @Select("SELECT * FROM inspect_generation_records WHERE request_id = #{requestId}")
    InspectGenerationRecord findByRequestId(String requestId);

    @Select("SELECT COUNT(*) > 0 FROM inspect_generation_records WHERE request_id = #{requestId}")
    boolean existsByRequestId(String requestId);

    // ---- 统计查询 ----

    /** 时间范围内的总生成量和代码行数 */
    @Select("SELECT COUNT(*), COALESCE(SUM(code_lines), 0) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    List<Object[]> totalStats(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 各分类统计 */
    @Select("SELECT category, COUNT(*) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY category")
    List<Object[]> countByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按用户统计排名 */
    @Select("SELECT user_id, user_name, team, COUNT(*), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY user_id, user_name, team ORDER BY COUNT(*) DESC")
    List<Object[]> rankingByUser(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按类型统计 */
    @Select("SELECT inspect_type, category, COUNT(*), COUNT(DISTINCT user_id) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY inspect_type, category ORDER BY COUNT(*) DESC")
    List<Object[]> statsByType(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按 OMRP 统计 */
    @Select("SELECT omrp_address, COUNT(*), COALESCE(SUM(code_lines), 0), " +
            "COUNT(DISTINCT user_id), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY omrp_address ORDER BY COUNT(*) DESC")
    List<Object[]> statsByOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按部门统计 */
    @Select("SELECT department, COUNT(*), COALESCE(SUM(code_lines), 0), " +
            "COUNT(DISTINCT user_id), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY department ORDER BY COUNT(*) DESC")
    List<Object[]> statsByDepartment(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按 PDU 统计 */
    @Select("SELECT pdu, COUNT(*), COALESCE(SUM(code_lines), 0), " +
            "COUNT(DISTINCT user_id), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY pdu ORDER BY COUNT(*) DESC")
    List<Object[]> statsByPdu(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按责任田统计 */
    @Select("SELECT responsibility_area, COUNT(*), COALESCE(SUM(code_lines), 0), " +
            "COUNT(DISTINCT user_id), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY responsibility_area ORDER BY COUNT(*) DESC")
    List<Object[]> statsByResponsibility(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按团队统计 */
    @Select("SELECT team, COUNT(*), COALESCE(SUM(code_lines), 0), " +
            "COUNT(DISTINCT user_id), MAX(generated_at) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY team ORDER BY COUNT(*) DESC")
    List<Object[]> statsByTeam(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 趋势查询 */
    @Select("SELECT DATE(generated_at), COUNT(*), COUNT(DISTINCT user_id) FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY DATE(generated_at) ORDER BY DATE(generated_at)")
    List<Object[]> trendByDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 明细查询（动态条件） */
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

    /** 活跃用户数 */
    @Select("SELECT COUNT(DISTINCT user_id) FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    long countDistinctUsers(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃团队数 */
    @Select("SELECT COUNT(DISTINCT team) FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    long countDistinctTeams(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃部门数 */
    @Select("SELECT COUNT(DISTINCT department) FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    long countDistinctDepartments(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃 PDU 数 */
    @Select("SELECT COUNT(DISTINCT pdu) FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    long countDistinctPdus(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃 OMRP 实例数 */
    @Select("SELECT COUNT(DISTINCT omrp_address) FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    long countDistinctOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 用户最常用巡检类型 */
    @Select("SELECT inspect_type, COUNT(*) FROM inspect_generation_records " +
            "WHERE user_id = #{userId} GROUP BY inspect_type ORDER BY COUNT(*) DESC")
    List<Object[]> favoriteTypeByUser(@Param("userId") String userId);
}
