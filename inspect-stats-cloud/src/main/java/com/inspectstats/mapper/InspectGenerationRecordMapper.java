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

    // ---- Stats queries (all return List<Map<String,Object>>) ----

    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end}")
    List<Map<String, Object>> totalStats(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT category, COUNT(*) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end} GROUP BY category")
    List<Map<String, Object>> countByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT user_id, user_name, team, COUNT(*) AS cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY user_id, user_name, team ORDER BY cnt DESC")
    List<Map<String, Object>> rankingByUser(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT inspect_type, category, COUNT(*) AS cnt, COUNT(DISTINCT user_id) AS user_cnt " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY inspect_type, category ORDER BY cnt DESC")
    List<Map<String, Object>> statsByType(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT omrp_address, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY omrp_address ORDER BY cnt DESC")
    List<Map<String, Object>> statsByOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT department AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY department ORDER BY cnt DESC")
    List<Map<String, Object>> statsByDepartment(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT pdu AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY pdu ORDER BY cnt DESC")
    List<Map<String, Object>> statsByPdu(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT responsibility_area AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY responsibility_area ORDER BY cnt DESC")
    List<Map<String, Object>> statsByResponsibility(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT team AS name, COUNT(*) AS cnt, COALESCE(SUM(code_lines), 0) AS total_lines, " +
            "COUNT(DISTINCT user_id) AS user_cnt, MAX(generated_at) AS last_at " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY team ORDER BY cnt DESC")
    List<Map<String, Object>> statsByTeam(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT DATE(generated_at) AS dt, COUNT(*) AS cnt, COUNT(DISTINCT user_id) AS user_cnt " +
            "FROM inspect_generation_records WHERE generated_at BETWEEN #{start} AND #{end} " +
            "GROUP BY dt ORDER BY dt")
    List<Map<String, Object>> trendByDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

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

    @Select("SELECT COUNT(DISTINCT user_id) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctUsers(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT COUNT(DISTINCT team) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctTeams(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT COUNT(DISTINCT department) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctDepartments(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT COUNT(DISTINCT pdu) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctPdus(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT COUNT(DISTINCT omrp_address) AS cnt FROM inspect_generation_records " +
            "WHERE generated_at BETWEEN #{start} AND #{end}")
    Long countDistinctOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT inspect_type, COUNT(*) AS cnt FROM inspect_generation_records " +
            "WHERE user_id = #{userId} GROUP BY inspect_type ORDER BY cnt DESC")
    List<Map<String, Object>> favoriteTypeByUser(@Param("userId") String userId);
}
