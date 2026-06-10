package com.inspectstats.repository;

import com.inspectstats.entity.InspectGenerationRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 巡检生成记录 Repository。
 */
@Repository
public interface InspectGenerationRecordRepository
        extends JpaRepository<InspectGenerationRecord, Long> {

    Optional<InspectGenerationRecord> findByTrackId(String trackId);

    Optional<InspectGenerationRecord> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);

    // ---- 统计查询 ----

    /** 时间范围内的总生成量和代码行数 */
    @Query("SELECT COUNT(r), COALESCE(SUM(r.codeLines), 0) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end")
    List<Object[]> totalStats(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 各分类统计 */
    @Query("SELECT r.category, COUNT(r) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.category")
    List<Object[]> countByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按用户统计排名 */
    @Query("SELECT r.userId, r.userName, r.team, COUNT(r), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.userId, r.userName, r.team ORDER BY COUNT(r) DESC")
    List<Object[]> rankingByUser(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按类型统计 */
    @Query("SELECT r.inspectType, r.category, COUNT(r), COUNT(DISTINCT r.userId) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.inspectType, r.category ORDER BY COUNT(r) DESC")
    List<Object[]> statsByType(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按 OMRP 统计 */
    @Query("SELECT r.omrpAddress, COUNT(r), COALESCE(SUM(r.codeLines), 0), "
            + "COUNT(DISTINCT r.userId), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.omrpAddress ORDER BY COUNT(r) DESC")
    List<Object[]> statsByOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按部门统计 */
    @Query("SELECT r.department, COUNT(r), COALESCE(SUM(r.codeLines), 0), "
            + "COUNT(DISTINCT r.userId), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.department ORDER BY COUNT(r) DESC")
    List<Object[]> statsByDepartment(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按 PDU 统计 */
    @Query("SELECT r.pdu, COUNT(r), COALESCE(SUM(r.codeLines), 0), "
            + "COUNT(DISTINCT r.userId), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.pdu ORDER BY COUNT(r) DESC")
    List<Object[]> statsByPdu(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按责任田统计 */
    @Query("SELECT r.responsibilityArea, COUNT(r), COALESCE(SUM(r.codeLines), 0), "
            + "COUNT(DISTINCT r.userId), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.responsibilityArea ORDER BY COUNT(r) DESC")
    List<Object[]> statsByResponsibility(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 按团队统计 */
    @Query("SELECT r.team, COUNT(r), COALESCE(SUM(r.codeLines), 0), "
            + "COUNT(DISTINCT r.userId), MAX(r.generatedAt) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY r.team ORDER BY COUNT(r) DESC")
    List<Object[]> statsByTeam(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 趋势查询 */
    @Query("SELECT DATE(r.generatedAt), COUNT(r), COUNT(DISTINCT r.userId) FROM InspectGenerationRecord r "
            + "WHERE r.generatedAt BETWEEN :start AND :end GROUP BY DATE(r.generatedAt) ORDER BY DATE(r.generatedAt)")
    List<Object[]> trendByDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 明细查询（分页在 Service 层处理） */
    @Query("SELECT r FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end "
            + "AND (:userId IS NULL OR r.userId = :userId) "
            + "AND (:type IS NULL OR r.inspectType = :type) "
            + "AND (:category IS NULL OR r.category = :category) "
            + "AND (:team IS NULL OR r.team = :team) "
            + "ORDER BY r.generatedAt DESC")
    List<InspectGenerationRecord> detailQuery(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                               @Param("userId") String userId, @Param("type") String type,
                               @Param("category") String category, @Param("team") String team);

    /** 活跃用户数 */
    @Query("SELECT COUNT(DISTINCT r.userId) FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end")
    long countDistinctUsers(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃团队数 */
    @Query("SELECT COUNT(DISTINCT r.team) FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end")
    long countDistinctTeams(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃部门数 */
    @Query("SELECT COUNT(DISTINCT r.department) FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end")
    long countDistinctDepartments(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃 PDU 数 */
    @Query("SELECT COUNT(DISTINCT r.pdu) FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end")
    long countDistinctPdus(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 活跃 OMRP 实例数 */
    @Query("SELECT COUNT(DISTINCT r.omrpAddress) FROM InspectGenerationRecord r WHERE r.generatedAt BETWEEN :start AND :end")
    long countDistinctOmrp(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 用户最常用巡检类型 */
    @Query("SELECT r.inspectType, COUNT(r) FROM InspectGenerationRecord r "
            + "WHERE r.userId = :userId GROUP BY r.inspectType ORDER BY COUNT(r) DESC")
    List<Object[]> favoriteTypeByUser(@Param("userId") String userId);
}
