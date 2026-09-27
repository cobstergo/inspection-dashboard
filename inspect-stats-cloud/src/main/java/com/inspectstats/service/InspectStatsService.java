package com.inspectstats.service;

import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.dto.TopSubmittersResponse;
import com.inspectstats.mapper.InspectItemMapper;
import com.inspectstats.mapper.OpReportMapper;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 巡检项统计与运营对比分析服务。
 *
 * <p>支撑页签一「巡检项统计」与页签二「运营对比分析」，
 * 口径见 docs/巡检统计运营看板设计文档.md 第 4、5、8 章。</p>
 */
@Service
public class InspectStatsService {

    /** 允许的时间范围（天） */
    private static final Set<Integer> ALLOWED_RANGES = Set.of(7, 14, 30, 90);

    /** 默认时间范围（天） */
    private static final int DEFAULT_RANGE_DAYS = 14;

    /** 季度统计回看天数（约两年） */
    private static final int QUARTER_LOOKBACK_DAYS = 730;

    /** 横向条形图最多展示的部门数 */
    private static final int TOP_DEPARTMENTS = 8;

    /** 提交人排行支持的时间维度 */
    private static final Set<String> ALLOWED_DIMS = Set.of("week", "month", "quarter");

    /** 提交人排行默认返回条数 */
    private static final int DEFAULT_SUBMITTER_LIMIT = 10;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final InspectItemMapper itemMapper;
    private final OpReportMapper opReportMapper;

    public InspectStatsService(InspectItemMapper itemMapper, OpReportMapper opReportMapper) {
        this.itemMapper = itemMapper;
        this.opReportMapper = opReportMapper;
    }

    /**
     * 页签一「巡检项统计」：KPI + 各图表数据集。
     *
     * @param rangeDays   时间范围（天），仅支持 7 / 14 / 30 / 90，为空时取 14
     * @param productType 产品类型筛选，为空表示全部类型；筛选后 KPI 与所有图表
     *                    均只统计该类型，与顶部筛选保持一致
     * @return 聚合结果
     */
    public InspectStatsOverviewResponse overview(Integer rangeDays, String productType) {
        int range = (rangeDays == null) ? DEFAULT_RANGE_DAYS : rangeDays;
        if (!ALLOWED_RANGES.contains(range)) {
            throw new IllegalArgumentException("Invalid range: " + range + ". Allowed: 7, 14, 30, 90");
        }
        String scope = (productType == null || productType.isBlank()) ? null : productType.trim();

        Map<String, Object> totals = itemMapper.kpiTotals(scope);
        long total = mapLong(totals, "total_items");
        long active = mapLong(totals, "active_items");
        long totalCodeLines = mapLong(totals, "total_code_lines");
        long productTypeCount = mapLong(itemMapper.countProductTypes(scope), "cnt");
        long departmentCount = mapLong(itemMapper.countDepartments(scope), "cnt");

        InspectStatsOverviewResponse.Kpi kpi = InspectStatsOverviewResponse.Kpi.builder()
                .totalItems(total)
                .activeItems(active)
                .activeRate(total > 0 ? round1(active * 100.0 / total) : 0.0)
                .productTypeCount(productTypeCount)
                .departmentCount(departmentCount)
                .totalCodeLines(totalCodeLines)
                .avgCodeLines(total > 0 ? totalCodeLines / total : 0L)
                .build();

        return InspectStatsOverviewResponse.builder()
                .kpi(kpi)
                .productTypes(toNameValues(itemMapper.statsByProductType(scope)))
                .departments(limit(toNameValues(itemMapper.statsByDepartment(scope)), TOP_DEPARTMENTS))
                .modules(toNameValues(itemMapper.statsByModule(scope)))
                .versions(toNameValues(itemMapper.statsByVersion(scope)))
                .daily(buildDailySeries(range, scope))
                .quarters(buildQuarters(total, scope))
                .build();
    }

    /**
     * 页签二「运营对比分析」：取最近两个统计期间做环比。
     *
     * <p>指标共 5 项：目标人数、覆盖人数、覆盖率、周活跃、使用频次。
     * 其中覆盖率依赖人工提供的目标人数（有值才算），另 4 项全部来自提交记录。</p>
     *
     * <p>原先还输出过「累计反馈」「闭环率」两项，但它们依赖反馈系统、在本库里恒为 NULL，
     * 已按要求去掉。</p>
     *
     * @return 期间对比结果；无数据时 metrics 为空列表
     */
    public OpsComparisonResponse opsComparison() {
        List<Map<String, Object>> rows = opReportMapper.findAllNewestFirst();
        if (rows.isEmpty()) {
            return OpsComparisonResponse.builder().metrics(List.of()).build();
        }
        Map<String, Object> cur = rows.get(0);
        Map<String, Object> prev = rows.size() > 1 ? rows.get(1) : null;

        List<OpsComparisonResponse.Metric> metrics = new ArrayList<>();
        metrics.add(metric("target_user_count", "目标人数", cur, prev, "", "本期目标覆盖人员"));
        metrics.add(metric("covered_user_count", "覆盖人数", cur, prev, "", "实际覆盖人员"));
        metrics.add(metric("coverage_rate", "覆盖率", cur, prev, "%", "覆盖人数 / 目标人数"));
        metrics.add(metric("week_active_count", "周活跃", cur, prev, "", "最近 7 天去重活跃人数"));
        metrics.add(metric("usage_freq", "使用频次", cur, prev, "次/人/周", "活跃人次 / 周活跃人数"));

        return OpsComparisonResponse.builder()
                .currentPeriod(mapStr(cur, "stat_period"))
                .previousPeriod(prev == null ? null : mapStr(prev, "stat_period"))
                .metrics(metrics)
                .build();
    }

    // ---- 内部实现 ----

    /**
     * 提交人排行：当前周期内提交量最高的提交人。
     *
     * <p>周期口径：周 = 自然周（周一起）、月 = 自然月、季 = 自然季；
     * 区间统一为「周期起点 ~ 今天」。起止日期在 Java 侧算好后交给 SQL，
     * 因此不需要任何一方数据库的日期函数。</p>
     *
     * @param dim         统计维度，支持 week / month / quarter，为空时取 week
     * @param productType 产品类型筛选，为空表示全部
     * @param limit       最多返回的提交人数，为空时取 {@value #DEFAULT_SUBMITTER_LIMIT}
     * @return 周期信息与按提交量降序的提交人列表
     */
    public TopSubmittersResponse topSubmitters(String dim, String productType, Integer limit) {
        String dimension = (dim == null || dim.isBlank()) ? "week" : dim.trim().toLowerCase();
        if (!ALLOWED_DIMS.contains(dimension)) {
            throw new IllegalArgumentException(
                    "Invalid dim: " + dim + ". Allowed: week, month, quarter");
        }

        LocalDate today = LocalDate.now();
        LocalDate start;
        switch (dimension) {
            case "month":
                start = today.withDayOfMonth(1);
                break;
            case "quarter":
                // 季度首月：1 / 4 / 7 / 10
                start = LocalDate.of(today.getYear(), ((today.getMonthValue() - 1) / 3) * 3 + 1, 1);
                break;
            case "week":
            default:
                // LocalDate.with(DayOfWeek) 按 ISO 周调整，周一为一周起点
                start = today.with(DayOfWeek.MONDAY);
                break;
        }

        String scope = (productType == null || productType.isBlank()) ? null : productType.trim();
        List<Map<String, Object>> rows = itemMapper.topSubmitters(
                start.atStartOfDay().format(TS_FMT),
                today.plusDays(1).atStartOfDay().format(TS_FMT),
                scope);

        long totalCount = 0L;
        for (Map<String, Object> row : rows) {
            totalCount += mapLong(row, "cnt");
        }

        List<TopSubmittersResponse.Submitter> all = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            long count = mapLong(row, "cnt");
            all.add(TopSubmittersResponse.Submitter.builder()
                    .empNo(mapStr(row, "emp_no"))
                    .empName(mapStr(row, "emp_name"))
                    .deptName(mapStr(row, "dept_name"))
                    .count(count)
                    .share(totalCount > 0 ? round1(count * 100.0 / totalCount) : 0.0)
                    .build());
        }

        int max = (limit == null || limit <= 0) ? DEFAULT_SUBMITTER_LIMIT : limit;
        List<TopSubmittersResponse.Submitter> top = all.size() <= max
                ? all
                : new ArrayList<>(all.subList(0, max));

        return TopSubmittersResponse.builder()
                .dimension(dimension)
                .startDate(start.format(ISO_DATE))
                .endDate(today.format(ISO_DATE))
                .totalCount(totalCount)
                .submitters(top)
                .build();
    }

    /**
     * 构造每日更新序列：本期 N 天 + 等长的上期 N 天，缺失日期补 0 保证曲线连续。
     *
     * @param rangeDays   本期天数
     * @param productType 产品类型筛选；为 null 表示全部
     */
    private InspectStatsOverviewResponse.DailySeries buildDailySeries(int rangeDays, String productType) {
        LocalDate today = LocalDate.now();
        LocalDate curStart = today.minusDays(rangeDays - 1L);
        LocalDate prevStart = curStart.minusDays(rangeDays);

        Map<String, Long> curMap = toDateCountMap(itemMapper.dailyUpdates(
                curStart.atStartOfDay().format(TS_FMT),
                today.plusDays(1).atStartOfDay().format(TS_FMT),
                productType));
        Map<String, Long> prevMap = toDateCountMap(itemMapper.dailyUpdates(
                prevStart.atStartOfDay().format(TS_FMT),
                curStart.atStartOfDay().format(TS_FMT),
                productType));

        List<InspectStatsOverviewResponse.DailyPoint> current = new ArrayList<>(rangeDays);
        List<InspectStatsOverviewResponse.DailyPoint> previous = new ArrayList<>(rangeDays);
        for (int i = 0; i < rangeDays; i++) {
            current.add(point(curStart.plusDays(i), curMap));
            previous.add(point(prevStart.plusDays(i), prevMap));
        }

        return InspectStatsOverviewResponse.DailySeries.builder()
                .rangeDays(rangeDays)
                .current(current)
                .previous(previous)
                .build();
    }

    private InspectStatsOverviewResponse.DailyPoint point(LocalDate date, Map<String, Long> counts) {
        String key = date.format(ISO_DATE);
        return InspectStatsOverviewResponse.DailyPoint.builder()
                .date(key)
                .label(key.substring(5))
                .count(counts.getOrDefault(key, 0L))
                .build();
    }

    private Map<String, Long> toDateCountMap(List<Map<String, Object>> rows) {
        Map<String, Long> map = new HashMap<>();
        for (Map<String, Object> row : rows) {
            String d = mapStr(row, "d");
            if (d != null) {
                map.merge(d, mapLong(row, "cnt"), Long::sum);
            }
        }
        return map;
    }

    /**
     * 季度统计：SQL 只按「年-月」聚合（季度提取在 SQLite / PostgreSQL 间不可移植），
     * 由本方法在 Java 侧折算到季度。
     *
     * <p>「活跃巡检项数」按月去重数累加后再以巡检项总数封顶 —— 月度去重数之和是季度
     * 去重数的上界，封顶后即得该季度有更新的巡检项数。</p>
     */
    private List<InspectStatsOverviewResponse.QuarterPoint> buildQuarters(long totalItems, String productType) {
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> rows = itemMapper.monthlyUpdates(
                today.minusDays(QUARTER_LOOKBACK_DAYS - 1L).atStartOfDay().format(TS_FMT),
                today.plusDays(1).atStartOfDay().format(TS_FMT),
                productType);

        Map<String, long[]> folded = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String ym = mapStr(row, "ym");
            if (ym == null || ym.length() < 7) {
                continue;
            }
            int year = Integer.parseInt(ym.substring(0, 4));
            int month = Integer.parseInt(ym.substring(5, 7));
            String key = year + "Q" + ((month + 2) / 3);
            long[] agg = folded.computeIfAbsent(key, k -> new long[2]);
            agg[0] += mapLong(row, "added");
            agg[1] += mapLong(row, "active_cnt");
        }

        List<InspectStatsOverviewResponse.QuarterPoint> quarters = new ArrayList<>(folded.size());
        for (Map.Entry<String, long[]> entry : folded.entrySet()) {
            quarters.add(InspectStatsOverviewResponse.QuarterPoint.builder()
                    .quarter(entry.getKey())
                    .added(entry.getValue()[0])
                    .activeCount(totalItems > 0 ? Math.min(entry.getValue()[1], totalItems) : entry.getValue()[1])
                    .build());
        }
        return quarters;
    }

    /**
     * 组装一项期间对比指标。
     *
     * <p><b>NULL 会一路传下去，不会被折算成 0</b>：{@code op_report} 里那几个从提交记录
     * 推不出来的指标（目标人数、覆盖率）库里就是 NULL —— 0 表示「确实是 0」，
     * null 表示「未知」，两者不能混为一谈。因此任一期为 null 时，变化量与环比也一并置 null。</p>
     */
    private OpsComparisonResponse.Metric metric(String key, String name,
                                                Map<String, Object> cur, Map<String, Object> prev,
                                                String unit, String note) {
        Double current = mapNullableDouble(cur, key);
        Double previous = mapNullableDouble(prev, key);

        Double change = (current != null && previous != null) ? round1(current - previous) : null;
        Double changePct = (change != null && previous != 0.0)
                ? round1(change / previous * 100.0)
                : null;
        Boolean isUp = change == null ? null : change >= 0;

        return OpsComparisonResponse.Metric.builder()
                .key(key)
                .name(name)
                .current(current == null ? null : round1(current))
                .previous(previous == null ? null : round1(previous))
                .change(change)
                .changePct(changePct)
                .isUp(isUp)
                .unit(unit)
                .note(note)
                .build();
    }

    private List<InspectStatsOverviewResponse.NameValue> toNameValues(List<Map<String, Object>> rows) {
        List<InspectStatsOverviewResponse.NameValue> list = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            list.add(InspectStatsOverviewResponse.NameValue.builder()
                    .name(mapStr(row, "name"))
                    .value(mapLong(row, "cnt"))
                    .build());
        }
        return list;
    }

    private <T> List<T> limit(List<T> list, int max) {
        return list.size() <= max ? list : new ArrayList<>(list.subList(0, max));
    }

    // ---- 跨库取值辅助（PG 的 COUNT 返回 BigInteger，SQLite 返回 Integer） ----

    static long mapLong(Map<String, Object> row, String key) {
        if (row == null) {
            return 0L;
        }
        Object v = row.get(key);
        return v instanceof Number number ? number.longValue() : 0L;
    }

    static double mapDouble(Map<String, Object> row, String key) {
        if (row == null) {
            return 0.0;
        }
        Object v = row.get(key);
        return v instanceof Number number ? number.doubleValue() : 0.0;
    }

    /**
     * 与 {@link #mapDouble} 的区别：列值为 NULL 时返回 null 而不是 0，
     * 用于「未知」与「真的是 0」需要区分的场景（见 {@code opsComparison}）。
     */
    static Double mapNullableDouble(Map<String, Object> row, String key) {
        if (row == null) {
            return null;
        }
        Object v = row.get(key);
        return v instanceof Number number ? number.doubleValue() : null;
    }

    static String mapStr(Map<String, Object> row, String key) {
        if (row == null) {
            return null;
        }
        Object v = row.get(key);
        return v == null ? null : v.toString();
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
