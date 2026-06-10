package com.inspectstats.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.repository.InspectGenerationRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 统计查询服务，提供所有统计维度的数据聚合和查询。
 *
 * <p>对应设计文档 4.2 的所有统计维度：</p>
 * <ul>
 *   <li>时间维度、人员维度、组织维度、责任田维度</li>
 *   <li>类型维度、地端维度、OMRP维度、代码量维度、分类维度</li>
 * </ul>
 */
@Service
public class StatsService {

    private static final Logger log = LoggerFactory.getLogger(StatsService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final InspectGenerationRecordRepository recordRepo;
    private final StatsQueryCache queryCache;
    private final ObjectMapper objectMapper;

    public StatsService(InspectGenerationRecordRepository recordRepo,
                        StatsQueryCache queryCache, ObjectMapper objectMapper) {
        this.recordRepo = recordRepo;
        this.queryCache = queryCache;
        this.objectMapper = objectMapper;
    }

    /**
     * 总体统计概览。
     */
    public StatsSummaryResponse summary(String startDate, String endDate, String team) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<Object[]> totalStats = recordRepo.totalStats(start, end);
        long totalGenerations = 0;
        long totalCodeLines = 0;
        if (!totalStats.isEmpty() && totalStats.get(0)[0] != null) {
            totalGenerations = ((Number) totalStats.get(0)[0]).longValue();
            totalCodeLines = totalStats.get(0)[1] != null ? ((Number) totalStats.get(0)[1]).longValue() : 0;
        }

        Map<String, Long> coverage = recordRepo.countByCategory(start, end).stream()
                .collect(Collectors.toMap(
                        row -> (String) row[0],
                        row -> ((Number) row[1]).longValue()
                ));

        return StatsSummaryResponse.builder()
                .period(StatsSummaryResponse.PeriodInfo.builder()
                        .start(startDate != null ? startDate : start.toLocalDate().toString())
                        .end(endDate != null ? endDate : end.toLocalDate().toString())
                        .build())
                .totalGenerations(totalGenerations)
                .totalCodeLines(totalCodeLines)
                .avgCodeLines(totalGenerations > 0 ? (double) totalCodeLines / totalGenerations : 0)
                .activeUsers(recordRepo.countDistinctUsers(start, end))
                .activeTeams(recordRepo.countDistinctTeams(start, end))
                .activeDepartments(recordRepo.countDistinctDepartments(start, end))
                .activePdus(recordRepo.countDistinctPdus(start, end))
                .activeClients(0) // 简化：从 clients 表关联，此处留作扩展
                .activeOmrpInstances(recordRepo.countDistinctOmrp(start, end))
                .responsibilityAreasCount(0)
                .inspectTypesCount(0)
                .coverage(coverage)
                .build();
    }

    /**
     * 按用户统计排名。
     */
    public UserStatsResponse byUser(String startDate, String endDate, String team, int topN) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<Object[]> rows = recordRepo.rankingByUser(start, end);
        List<UserStatsResponse.UserRankItem> ranking = new ArrayList<>();
        int rank = 0;
        for (Object[] row : rows) {
            if (rank >= topN) break;
            rank++;
            String userId = (String) row[0];

            // 获取最常用类型
            List<Object[]> favRows = recordRepo.favoriteTypeByUser(userId);
            String favType = favRows.isEmpty() ? null : (String) favRows.get(0)[0];

            ranking.add(UserStatsResponse.UserRankItem.builder()
                    .rank(rank)
                    .userId(userId)
                    .userName((String) row[1])
                    .team((String) row[2])
                    .count(((Number) row[3]).longValue())
                    .lastGeneratedAt(row[4] != null ? row[4].toString() : null)
                    .favoriteType(favType)
                    .build());
        }

        return UserStatsResponse.builder().ranking(ranking).build();
    }

    /**
     * 按巡检类型统计。
     */
    public TypeStatsResponse byType(String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<Object[]> rows = recordRepo.statsByType(start, end);
        List<TypeStatsResponse.TypeStatItem> types = rows.stream().map(row ->
                TypeStatsResponse.TypeStatItem.builder()
                        .type((String) row[0])
                        .category((String) row[1])
                        .count(((Number) row[2]).longValue())
                        .userCount(((Number) row[3]).longValue())
                        .avgPerUser(((Number) row[3]).longValue() > 0
                                ? (double) ((Number) row[2]).longValue() / ((Number) row[3]).longValue() : 0)
                        .build()
        ).collect(Collectors.toList());

        return TypeStatsResponse.builder().types(types).build();
    }

    /**
     * 按 OMRP 统计。
     */
    public OmrpStatsResponse byOmrp(String startDate, String endDate, int topN) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<Object[]> rows = recordRepo.statsByOmrp(start, end);
        List<OmrpStatsResponse.OmrpStatItem> stats = new ArrayList<>();
        int count = 0;
        for (Object[] row : rows) {
            if (count >= topN) break;
            count++;
            long generationCount = ((Number) row[1]).longValue();
            long totalCodeLines = row[2] != null ? ((Number) row[2]).longValue() : 0;
            stats.add(OmrpStatsResponse.OmrpStatItem.builder()
                    .omrpAddress((String) row[0])
                    .generationCount(generationCount)
                    .totalCodeLines(totalCodeLines)
                    .avgCodeLines(generationCount > 0 ? (double) totalCodeLines / generationCount : 0)
                    .activeUsers(((Number) row[3]).longValue())
                    .lastGeneratedAt(row[4] != null ? row[4].toString() : null)
                    .build());
        }

        return OmrpStatsResponse.builder().omrpStats(stats).build();
    }

    /**
     * 按部门统计。
     */
    public List<OrgStatsItem> byDepartment(String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);
        return mapOrgStats(recordRepo.statsByDepartment(start, end));
    }

    /**
     * 按 PDU 统计。
     */
    public List<OrgStatsItem> byPdu(String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);
        return mapOrgStats(recordRepo.statsByPdu(start, end));
    }

    /**
     * 按责任田统计。
     */
    public List<OrgStatsItem> byResponsibility(String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);
        return mapOrgStats(recordRepo.statsByResponsibility(start, end));
    }

    /**
     * 按团队统计。
     */
    public List<OrgStatsItem> byTeam(String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);
        return mapOrgStats(recordRepo.statsByTeam(start, end));
    }

    /**
     * 生成趋势。
     */
    public TrendResponse trend(String granularity, String userId, String startDate, String endDate) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<Object[]> rows = recordRepo.trendByDay(start, end);
        List<TrendResponse.TrendPoint> points = rows.stream().map(row ->
                TrendResponse.TrendPoint.builder()
                        .date(row[0].toString())
                        .count(((Number) row[1]).longValue())
                        .uniqueUsers(((Number) row[2]).longValue())
                        .build()
        ).collect(Collectors.toList());

        return TrendResponse.builder()
                .granularity(granularity)
                .points(points)
                .build();
    }

    /**
     * 明细查询（分页）。
     */
    public PageResult<DetailQueryResponse> detail(String userId, String type, String category,
                                                   String team, String startDate, String endDate,
                                                   int page, int pageSize) {
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);

        List<InspectGenerationRecord> allRows = recordRepo.detailQuery(start, end, userId, type, category, team);
        long total = allRows.size();

        // 手动分页
        int fromIndex = (page - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, allRows.size());
        if (fromIndex >= allRows.size()) {
            return PageResult.of(total, page, pageSize, List.of());
        }

        List<DetailQueryResponse> records = allRows.subList(fromIndex, toIndex).stream()
                .map(r -> {
                    return DetailQueryResponse.builder()
                            .trackId(r.getTrackId())
                            .inspectId(r.getInspectId())
                            .userId(r.getUserId())
                            .userName(r.getUserName())
                            .team(r.getTeam())
                            .department(r.getDepartment())
                            .pdu(r.getPdu())
                            .inspectType(r.getInspectType())
                            .inspectTarget(r.getInspectTarget())
                            .category(r.getCategory())
                            .omrpAddress(r.getOmrpAddress())
                            .responsibilityArea(r.getResponsibilityArea())
                            .codeLines(r.getCodeLines())
                            .generatedAt(r.getGeneratedAt() != null ? r.getGeneratedAt().toString() : null)
                            .sourceIp(r.getSourceIp())
                            .hostname(r.getHostname())
                            .build();
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        return PageResult.of(total, page, pageSize, records);
    }

    // ---- 辅助方法 ----

    private List<OrgStatsItem> mapOrgStats(List<Object[]> rows) {
        return rows.stream().map(row -> {
            long generationCount = ((Number) row[1]).longValue();
            long totalCodeLines = row[2] != null ? ((Number) row[2]).longValue() : 0;
            return OrgStatsItem.builder()
                    .name((String) row[0])
                    .generationCount(generationCount)
                    .totalCodeLines(totalCodeLines)
                    .avgCodeLines(generationCount > 0 ? (double) totalCodeLines / generationCount : 0)
                    .activeUsers(((Number) row[3]).longValue())
                    .lastGeneratedAt(row[4] != null ? row[4].toString() : null)
                    .build();
        }).collect(Collectors.toList());
    }

    private LocalDateTime parseStart(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return LocalDate.now().minusDays(30).atStartOfDay();
        }
        return LocalDate.parse(dateStr, DATE_FMT).atStartOfDay();
    }

    private LocalDateTime parseEnd(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return LocalDate.now().plusDays(1).atStartOfDay();
        }
        return LocalDate.parse(dateStr, DATE_FMT).plusDays(1).atStartOfDay();
    }
}


