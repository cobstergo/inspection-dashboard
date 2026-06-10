package com.inspectstats.service;

import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class StatsService {

    private static final Logger log = LoggerFactory.getLogger(StatsService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final InspectGenerationRecordMapper recordMapper;
    private final StatsQueryCache queryCache;
    private final ObjectMapper objectMapper;

    public StatsService(InspectGenerationRecordMapper recordMapper,
                        StatsQueryCache queryCache, ObjectMapper objectMapper) {
        this.recordMapper = recordMapper;
        this.queryCache = queryCache;
        this.objectMapper = objectMapper;
    }

    // ---- 日期工具：统一转为 ISO 字符串传给 MyBatis ----

    private String fmtStart(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().minusDays(30).atStartOfDay().toString();
        return LocalDate.parse(dateStr, DATE_FMT).atStartOfDay().toString();
    }

    private String fmtEnd(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().plusDays(1).atStartOfDay().toString();
        return LocalDate.parse(dateStr, DATE_FMT).plusDays(1).atStartOfDay().toString();
    }

    // ---- Map 取值辅助 ----

    private long mapLong(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    private String mapStr(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v != null ? v.toString() : null;
    }

    // ---- API 方法 ----

    public StatsSummaryResponse summary(String startDate, String endDate, String team) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<Map<String, Object>> rows = recordMapper.totalStats(start, end);
        long totalGenerations = rows.isEmpty() ? 0 : mapLong(rows.get(0), "cnt");
        long totalCodeLines = rows.isEmpty() ? 0 : mapLong(rows.get(0), "total_lines");

        Map<String, Long> coverage = recordMapper.countByCategory(start, end).stream()
                .collect(Collectors.toMap(
                        row -> mapStr(row, "category"),
                        row -> mapLong(row, "cnt"),
                        (a, b) -> a,
                        LinkedHashMap::new));

        return StatsSummaryResponse.builder()
                .period(StatsSummaryResponse.PeriodInfo.builder()
                        .start(startDate != null ? startDate : start.substring(0, 10))
                        .end(endDate != null ? endDate : end.substring(0, 10))
                        .build())
                .totalGenerations(totalGenerations)
                .totalCodeLines(totalCodeLines)
                .avgCodeLines(totalGenerations > 0 ? (double) totalCodeLines / totalGenerations : 0)
                .activeUsers(recordMapper.countDistinctUsers(start, end) != null ? recordMapper.countDistinctUsers(start, end) : 0)
                .activeTeams(recordMapper.countDistinctTeams(start, end) != null ? recordMapper.countDistinctTeams(start, end) : 0)
                .activeDepartments(recordMapper.countDistinctDepartments(start, end) != null ? recordMapper.countDistinctDepartments(start, end) : 0)
                .activePdus(recordMapper.countDistinctPdus(start, end) != null ? recordMapper.countDistinctPdus(start, end) : 0)
                .activeClients(0)
                .activeOmrpInstances(recordMapper.countDistinctOmrp(start, end) != null ? recordMapper.countDistinctOmrp(start, end) : 0)
                .responsibilityAreasCount(0)
                .inspectTypesCount(0)
                .coverage(coverage)
                .build();
    }

    public UserStatsResponse byUser(String startDate, String endDate, String team, int topN) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<Map<String, Object>> rows = recordMapper.rankingByUser(start, end);
        List<UserStatsResponse.UserRankItem> ranking = new ArrayList<>();
        int rank = 0;
        for (Map<String, Object> row : rows) {
            if (rank >= topN) break;
            rank++;
            String userId = mapStr(row, "user_id");

            List<Map<String, Object>> favRows = recordMapper.favoriteTypeByUser(userId);
            String favType = favRows.isEmpty() ? null : mapStr(favRows.get(0), "inspect_type");

            ranking.add(UserStatsResponse.UserRankItem.builder()
                    .rank(rank)
                    .userId(userId)
                    .userName(mapStr(row, "user_name"))
                    .team(mapStr(row, "team"))
                    .count(mapLong(row, "cnt"))
                    .lastGeneratedAt(mapStr(row, "last_at"))
                    .favoriteType(favType)
                    .build());
        }

        return UserStatsResponse.builder().ranking(ranking).build();
    }

    public TypeStatsResponse byType(String startDate, String endDate) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<TypeStatsResponse.TypeStatItem> types = recordMapper.statsByType(start, end).stream()
                .map(row -> {
                    long cnt = mapLong(row, "cnt");
                    long userCnt = mapLong(row, "user_cnt");
                    return TypeStatsResponse.TypeStatItem.builder()
                            .type(mapStr(row, "inspect_type"))
                            .category(mapStr(row, "category"))
                            .count(cnt)
                            .userCount(userCnt)
                            .avgPerUser(userCnt > 0 ? (double) cnt / userCnt : 0)
                            .build();
                })
                .collect(Collectors.toList());

        return TypeStatsResponse.builder().types(types).build();
    }

    public OmrpStatsResponse byOmrp(String startDate, String endDate, int topN) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<Map<String, Object>> rows = recordMapper.statsByOmrp(start, end);
        List<OmrpStatsResponse.OmrpStatItem> stats = new ArrayList<>();
        int count = 0;
        for (Map<String, Object> row : rows) {
            if (count >= topN) break;
            count++;
            long cnt = mapLong(row, "cnt");
            long lines = mapLong(row, "total_lines");
            stats.add(OmrpStatsResponse.OmrpStatItem.builder()
                    .omrpAddress(mapStr(row, "omrp_address"))
                    .generationCount(cnt)
                    .totalCodeLines(lines)
                    .avgCodeLines(cnt > 0 ? (double) lines / cnt : 0)
                    .activeUsers(mapLong(row, "user_cnt"))
                    .lastGeneratedAt(mapStr(row, "last_at"))
                    .build());
        }

        return OmrpStatsResponse.builder().omrpStats(stats).build();
    }

    public List<OrgStatsItem> byDepartment(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByDepartment(fmtStart(startDate), fmtEnd(endDate)));
    }

    public List<OrgStatsItem> byPdu(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByPdu(fmtStart(startDate), fmtEnd(endDate)));
    }

    public List<OrgStatsItem> byResponsibility(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByResponsibility(fmtStart(startDate), fmtEnd(endDate)));
    }

    public List<OrgStatsItem> byTeam(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByTeam(fmtStart(startDate), fmtEnd(endDate)));
    }

    public TrendResponse trend(String granularity, String userId, String startDate, String endDate) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<TrendResponse.TrendPoint> points = recordMapper.trendByDay(start, end).stream()
                .map(row -> TrendResponse.TrendPoint.builder()
                        .date(mapStr(row, "dt"))
                        .count(mapLong(row, "cnt"))
                        .uniqueUsers(mapLong(row, "user_cnt"))
                        .build())
                .collect(Collectors.toList());

        return TrendResponse.builder()
                .granularity(granularity)
                .points(points)
                .build();
    }

    public PageResult<DetailQueryResponse> detail(String userId, String type, String category,
                                                   String team, String startDate, String endDate,
                                                   int page, int pageSize) {
        String start = fmtStart(startDate);
        String end = fmtEnd(endDate);

        List<InspectGenerationRecord> allRows = recordMapper.detailQuery(start, end, userId, type, category, team);
        long total = allRows.size();

        int fromIndex = (page - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, allRows.size());
        if (fromIndex >= allRows.size()) {
            return PageResult.of(total, page, pageSize, List.of());
        }

        List<DetailQueryResponse> records = allRows.subList(fromIndex, toIndex).stream()
                .map(r -> DetailQueryResponse.builder()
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
                        .build())
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        return PageResult.of(total, page, pageSize, records);
    }

    private List<OrgStatsItem> mapOrgStats(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> {
            long cnt = mapLong(row, "cnt");
            long lines = mapLong(row, "total_lines");
            return OrgStatsItem.builder()
                    .name(mapStr(row, "name"))
                    .generationCount(cnt)
                    .totalCodeLines(lines)
                    .avgCodeLines(cnt > 0 ? (double) lines / cnt : 0)
                    .activeUsers(mapLong(row, "user_cnt"))
                    .lastGeneratedAt(mapStr(row, "last_at"))
                    .build();
        }).collect(Collectors.toList());
    }
}
