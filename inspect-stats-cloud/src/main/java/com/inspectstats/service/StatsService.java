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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class StatsService {

    private static final Logger log = LoggerFactory.getLogger(StatsService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final java.util.regex.Pattern DATE_PATTERN = java.util.regex.Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private final InspectGenerationRecordMapper recordMapper;
    private final StatsQueryCache queryCache;
    private final ObjectMapper objectMapper;

    public StatsService(InspectGenerationRecordMapper recordMapper,
                        StatsQueryCache queryCache, ObjectMapper objectMapper) {
        this.recordMapper = recordMapper;
        this.queryCache = queryCache;
        this.objectMapper = objectMapper;
    }

    // ---- Date utilities: convert to ISO strings for MyBatis ----

    /**
     * Validate date string format to prevent injection.
     * Only {@code yyyy-MM-dd} is accepted.
     *
     * @param dateStr date string to validate
     * @throws IllegalArgumentException if format is invalid
     */
    private void validateDate(String dateStr) {
        if (!DATE_PATTERN.matcher(dateStr).matches()) {
            throw new IllegalArgumentException(
                    "Invalid date format: '" + dateStr + "'. Expected yyyy-MM-dd");
        }
    }

    private LocalDateTime fmtStart(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().minusDays(30).atStartOfDay();
        validateDate(dateStr);
        return LocalDate.parse(dateStr, DATE_FMT).atStartOfDay();
    }

    private LocalDateTime fmtEnd(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().plusDays(1).atStartOfDay();
        validateDate(dateStr);
        return LocalDate.parse(dateStr, DATE_FMT).plusDays(1).atStartOfDay();
    }

    // ---- Map value helpers ----

    private long mapLong(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    private String mapStr(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v != null ? v.toString() : null;
    }

    // ---- API methods ----

    /**
     * Overall stats summary.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @param team      team name filter, optional
     * @return overview with total generations, code lines, active dimensions, and category distribution
     */
    public StatsSummaryResponse summary(String startDate, String endDate, String team) {
        LocalDateTime start = fmtStart(startDate);
        LocalDateTime end = fmtEnd(endDate);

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
                        .start(startDate != null ? startDate : start.toLocalDate().toString())
                        .end(endDate != null ? endDate : end.toLocalDate().toString())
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

    /**
     * User ranking stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @param team      team name filter, optional
     * @param topN      return top N users
     * @return user ranking list with most-used inspection type per user
     */
    public UserStatsResponse byUser(String startDate, String endDate, String team, int topN) {
        LocalDateTime start = fmtStart(startDate);
        LocalDateTime end = fmtEnd(endDate);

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

    /**
     * Inspection type stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @return count, user count, and avg per user for each inspection type
     */
    public TypeStatsResponse byType(String startDate, String endDate) {
        LocalDateTime start = fmtStart(startDate);
        LocalDateTime end = fmtEnd(endDate);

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

    /**
     * OMRP instance stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @param topN      return top N OMRP instances
     * @return generation count, code lines, and active users per OMRP instance
     */
    public OmrpStatsResponse byOmrp(String startDate, String endDate, int topN) {
        LocalDateTime start = fmtStart(startDate);
        LocalDateTime end = fmtEnd(endDate);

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

    /**
     * Department stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @return generation count, code lines, and active users per department
     */
    public List<OrgStatsItem> byDepartment(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByDepartment(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * PDU stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @return generation count, code lines, and active users per PDU
     */
    public List<OrgStatsItem> byPdu(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByPdu(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * Responsibility area stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @return generation count, code lines, and active users per responsibility area
     */
    public List<OrgStatsItem> byResponsibility(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByResponsibility(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * Team stats.
     *
     * @param startDate start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate   end date (yyyy-MM-dd), defaults to today
     * @return generation count, code lines, and active users per team
     */
    public List<OrgStatsItem> byTeam(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByTeam(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * Generation trend.
     *
     * @param granularity granularity (day / week / month)
     * @param userId      user ID filter, optional
     * @param startDate   start date (yyyy-MM-dd), defaults to 30 days ago
     * @param endDate     end date (yyyy-MM-dd), defaults to today
     * @return trend data points aggregated by granularity
     */
    public TrendResponse trend(String granularity, String userId, String startDate, String endDate) {
        LocalDateTime start = fmtStart(startDate);
        LocalDateTime end = fmtEnd(endDate);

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

    /**
     * Detail query (paginated).
     *
     * @param req query request with user/type/category/team filters and pagination
     * @return paginated inspection generation detail records
     */
    public PageResult<DetailQueryResponse> detail(DetailQueryRequest req) {
        LocalDateTime start = fmtStart(req.getStartDate());
        LocalDateTime end = fmtEnd(req.getEndDate());

        List<InspectGenerationRecord> allRows = recordMapper.detailQuery(
                start, end,
                req.getUserId(), req.getType(), req.getCategory(), req.getTeam());
        long total = allRows.size();

        int page = req.getPage();
        int pageSize = req.getPageSize();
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
