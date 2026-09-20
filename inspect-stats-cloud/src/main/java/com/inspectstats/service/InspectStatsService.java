package com.inspectstats.service;

import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.mapper.InspectItemMapper;
import com.inspectstats.mapper.OpReportMapper;
import org.springframework.stereotype.Service;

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

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final InspectItemMapper itemMapper;
    private final OpReportMapper opReportMapper;

    public InspectStatsService(InspectItemMapper itemMapper, OpReportMapper opReportMapper) {
        this.itemMapper = itemMapper;
        this.opReportMapper = opReportMapper;
    }

    /**
     * 页签一「巡检项统计」：KPI + 7 张图表数据集。
     *
     * @param rangeDays 时间范围（天），仅支持 7 / 14 / 30 / 90，为空时取 14
     * @return 聚合结果
     */
    public InspectStatsOverviewResponse overview(Integer rangeDays) {
        int range = (rangeDays == null) ? DEFAULT_RANGE_DAYS : rangeDays;
        if (!ALLOWED_RANGES.contains(range)) {
            throw new IllegalArgumentException("Invalid range: " + range + ". Allowed: 7, 14, 30, 90");
        }

        Map<String, Object> totals = itemMapper.kpiTotals();
        long total = mapLong(totals, "total_items");
        long active = mapLong(totals, "active_items");
        long totalCodeLines = mapLong(totals, "total_code_lines");
        long productTypeCount = mapLong(itemMapper.countProductTypes(), "cnt");
        long departmentCount = mapLong(itemMapper.countDepartments(), "cnt");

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
                .productTypes(toNameValues(itemMapper.statsByProductType()))
                .departments(limit(toNameValues(itemMapper.statsByDepartment()), TOP_DEPARTMENTS))
                .modules(toNameValues(itemMapper.statsByModule()))
                .versions(toNameValues(itemMapper.statsByVersion()))
                .daily(buildDailySeries(range))
                .quarters(buildQuarters(total))
                .build();
    }

    /**
     * 页签二「运营对比分析」：取最近两个统计期间做环比。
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
        metrics.add(metric("cumulative_feedback", "累计反馈", cur, prev, "", "历史累计反馈条数"));
        metrics.add(metric("closure_rate", "闭环率", cur, prev, "%", "反馈闭环处理比例"));

        return OpsComparisonResponse.builder()
                .currentPeriod(mapStr(cur, "stat_period"))
                .previousPeriod(prev == null ? null : mapStr(prev, "stat_period"))
                .metrics(metrics)
                .build();
    }

    // ---- 内部实现 ----

    /**
     * 构造每日更新序列：本期 N 天 + 等长的上期 N 天，缺失日期补 0 保证曲线连续。
     */
    private InspectStatsOverviewResponse.DailySeries buildDailySeries(int rangeDays) {
        LocalDate today = LocalDate.now();
        LocalDate curStart = today.minusDays(rangeDays - 1L);
        LocalDate prevStart = curStart.minusDays(rangeDays);

        Map<String, Long> curMap = toDateCountMap(itemMapper.dailyUpdates(
                curStart.atStartOfDay().format(TS_FMT),
                today.plusDays(1).atStartOfDay().format(TS_FMT)));
        Map<String, Long> prevMap = toDateCountMap(itemMapper.dailyUpdates(
                prevStart.atStartOfDay().format(TS_FMT),
                curStart.atStartOfDay().format(TS_FMT)));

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
    private List<InspectStatsOverviewResponse.QuarterPoint> buildQuarters(long totalItems) {
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> rows = itemMapper.monthlyUpdates(
                today.minusDays(QUARTER_LOOKBACK_DAYS - 1L).atStartOfDay().format(TS_FMT),
                today.plusDays(1).atStartOfDay().format(TS_FMT));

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

    private OpsComparisonResponse.Metric metric(String key, String name,
                                                Map<String, Object> cur, Map<String, Object> prev,
                                                String unit, String note) {
        double current = mapDouble(cur, key);
        double previous = prev == null ? 0.0 : mapDouble(prev, key);
        double change = current - previous;
        double changePct = previous != 0.0 ? round1(change / previous * 100.0) : 0.0;
        return OpsComparisonResponse.Metric.builder()
                .key(key)
                .name(name)
                .current(round1(current))
                .previous(round1(previous))
                .change(round1(change))
                .changePct(changePct)
                .isUp(change >= 0)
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
