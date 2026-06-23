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

    private LocalDateTime fmtStart(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().minusDays(30).atStartOfDay();
        return LocalDate.parse(dateStr, DATE_FMT).atStartOfDay();
    }

    private LocalDateTime fmtEnd(String dateStr) {
        if (dateStr == null || dateStr.isBlank())
            return LocalDate.now().plusDays(1).atStartOfDay();
        return LocalDate.parse(dateStr, DATE_FMT).plusDays(1).atStartOfDay();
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

    /**
     * 总体统计概览。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @param team      团队名称过滤，为空则不限
     * @return 包含生成总量、代码行数、活跃维度、巡检类别分布的概览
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
     * 按用户排名统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @param team      团队名称过滤，为空则不限
     * @param topN      返回前 N 名用户
     * @return 用户排名列表，含每人最常用的巡检类型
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
     * 按巡检类型统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 各巡检类型的生成次数、用户数、人均次数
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
     * 按 OMRP 实例统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @param topN      返回前 N 个 OMRP 实例
     * @return OMRP 实例维度的生成量、代码行数、活跃用户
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
     * 按部门统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 各部门的生成量、代码行数、活跃用户
     */
    public List<OrgStatsItem> byDepartment(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByDepartment(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * 按 PDU 统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 各 PDU 的生成量、代码行数、活跃用户
     */
    public List<OrgStatsItem> byPdu(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByPdu(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * 按责任田统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 各责任田的生成量、代码行数、活跃用户
     */
    public List<OrgStatsItem> byResponsibility(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByResponsibility(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * 按团队统计。
     *
     * @param startDate 开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate   结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 各团队的生成量、代码行数、活跃用户
     */
    public List<OrgStatsItem> byTeam(String startDate, String endDate) {
        return mapOrgStats(recordMapper.statsByTeam(fmtStart(startDate), fmtEnd(endDate)));
    }

    /**
     * 生成趋势。
     *
     * @param granularity 时间粒度 (day / week / month)
     * @param userId      用户 ID 过滤，为空则不限
     * @param startDate   开始日期 (yyyy-MM-dd)，为空则默认 30 天前
     * @param endDate     结束日期 (yyyy-MM-dd)，为空则默认今天
     * @return 按时间粒度聚合的趋势数据点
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
     * 明细查询（分页）。
     *
     * @param req 查询请求，包含用户/类型/分类/团队过滤条件及分页参数
     * @return 分页的巡检生成明细记录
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
