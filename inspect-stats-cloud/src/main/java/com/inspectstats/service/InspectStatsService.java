package com.inspectstats.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.RowValues;
import com.inspectstats.common.Texts;
import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.dto.TopSubmittersResponse;
import com.inspectstats.mapper.InspectItemMapper;
import com.inspectstats.mapper.OpReportMapper;

/**
 * 巡检项统计与运营对比分析服务。
 *
 * <p>支撑页签一「巡检项统计」与页签二「运营对比分析」，
 * 口径见 docs/巡检统计运营看板设计文档.md 第 4、5、8 章。</p>
 *
 * <p><b>空值约定</b></p>
 * <p>本类内部一律用 {@link Optional} 表达「没有这个值」，不再用 {@code null} 传递，
 * 也不再散写 {@code x == null || x.isBlank()}（交给 {@link Texts}）。</p>
 * <ul>
 *   <li><b>查询结果取值</b>：行、列都可能缺失，统一交给 {@link RowValues} 折叠成 Optional；
 *       {@link RowValues#longOrZero} 这类「缺失即 0」的聚合另有约定，见其注释</li>
 *   <li><b>Unknown 与 0 必须分开</b>：运营指标里 {@code null} 表示「未知」、{@code 0} 表示
 *       「确实是 0」，因此取指标一律用 {@code optDouble}（返回 OptionalDouble），绝不用「缺失即 0」的取法</li>
 *   <li><b>输出边界</b>：{@code InspectStatsOverviewResponse} 等 DTO 的字段必须是可空的
 *       —— Jackson 要按 JSON 契约输出 {@code null}（前端据此显示 {@code -}），
 *       所以在这一层显式写 {@code orElse(null)}，让「故意留空」一眼可见</li>
 *   <li><b>MyBatis 边界</b>：{@code #{param}} 与 {@code <if test="x != null">} 都不认识
 *       {@code Optional}，传给 Mapper 的字符串因此用 {@link Texts#trimmedOrNull} 落回 {@code null}</li>
 * </ul>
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

    /**
     * 浮点「视为 0」的阈值。
     *
     * <p>浮点数不要用 {@code ==} / {@code !=} 判等：{@code 0.1 + 0.2 != 0.3} 这种结果
     * 在业务数据里随处可见。环比的分母判断尤其危险 —— 上期是 1e-300 时直接相除会得到
     * 天文数字，比判等失败更难排查。1e-9 远小于业务上的任何有效比例（覆盖率、频次都保留一位小数）。</p>
     */
    private static final double RATIO_EPSILON = 1e-9;

    /**
     * 「运营对比分析」展示的指标清单。
     *
     * <p>指标是**数据**而不是逻辑：{@code key} 与 {@code op_report} 的列名一一对应，
     * 增减指标只改这张表，不需要动 {@link #opsComparison()} 的流程。此前是 5 行写死的
     * {@code metrics.add(...)}，顺序、单位与口径说明散落在调用点上。</p>
     */
    private static final List<OpsMetricDefinition> OPS_METRICS = List.of(
            new OpsMetricDefinition("target_user_count", "目标人数", "", "本期目标覆盖人员"),
            new OpsMetricDefinition("covered_user_count", "覆盖人数", "", "实际覆盖人员"),
            new OpsMetricDefinition("coverage_rate", "覆盖率", "%", "覆盖人数 / 目标人数"),
            new OpsMetricDefinition("week_active_count", "周活跃", "", "最近 7 天去重活跃人数"),
            new OpsMetricDefinition("usage_freq", "使用频次", "次/人/周", "活跃人次 / 周活跃人数"));

    /** 日期展示格式（yyyy-MM-dd）；时间戳边界统一走 {@link DateRanges} */
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final InspectItemMapper itemMapper;
    private final OpReportMapper opReportMapper;

    /**
     * 构造服务。
     *
     * @param itemMapper     巡检项统计聚合 Mapper（KPI、各维度分布、日/月更新量）
     * @param opReportMapper 运营报告 Mapper；取最近两个统计期间做环比
     */
    public InspectStatsService(InspectItemMapper itemMapper, OpReportMapper opReportMapper) {
        this.itemMapper = itemMapper;
        this.opReportMapper = opReportMapper;
    }

    /**
     * 页签一「巡检项统计」：KPI + 各图表数据集。
     *
     * @param rangeDays   时间范围（天），仅支持 7 / 14 / 30 / 90，为空时取
     *                    {@value #DEFAULT_RANGE_DAYS}
     * @param productType 产品类型筛选，为空表示全部类型；筛选后 KPI 与所有图表
     *                    均只统计该类型，与顶部筛选保持一致
     * @return 聚合结果
     * @throws IllegalArgumentException {@code rangeDays} 不在 7 / 14 / 30 / 90 之内时抛出
     *         （错误码 1001）
     */
    public InspectStatsOverviewResponse overview(Integer rangeDays, String productType) {
        int range = Optional.ofNullable(rangeDays).orElse(DEFAULT_RANGE_DAYS);
        if (!ALLOWED_RANGES.contains(range)) {
            throw new IllegalArgumentException("Invalid range: " + range + ". Allowed: 7, 14, 30, 90");
        }
        String scope = Texts.trimmedOrNull(productType);

        Map<String, Object> totals = itemMapper.kpiTotals(scope);
        long total = RowValues.longOrZero(totals, "total_items");
        long active = RowValues.longOrZero(totals, "active_items");
        long totalCodeLines = RowValues.longOrZero(totals, "total_code_lines");
        long productTypeCount = RowValues.longOrZero(itemMapper.countProductTypes(scope), "cnt");
        long departmentCount = RowValues.longOrZero(itemMapper.countDepartments(scope), "cnt");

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
        Optional<Map<String, Object>> cur = rows.stream().findFirst();
        if (cur.isEmpty()) {
            return OpsComparisonResponse.builder().metrics(List.of()).build();
        }
        // 环比需要最近两个期间；只有一期时上期为空，四项「上期/变化/环比」字段随之留空
        Optional<Map<String, Object>> prev = rows.stream().skip(1).findFirst();

        List<OpsComparisonResponse.Metric> metrics = OPS_METRICS.stream()
                .map(definition -> metric(definition, cur.get(), prev))
                .toList();

        return OpsComparisonResponse.builder()
                .currentPeriod(RowValues.optStr(cur.get(), "stat_period").orElse(null))
                .previousPeriod(prev.flatMap(row -> RowValues.optStr(row, "stat_period"))
                        .orElse(null))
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
     * @param limit       最多返回的提交人数，为空或非正数时取
     *                    {@value #DEFAULT_SUBMITTER_LIMIT}
     * @return 周期信息与按提交量降序的提交人列表；无提交记录时列表为空
     * @throws IllegalArgumentException {@code dim} 不在 week / month / quarter 之内时抛出
     *         （错误码 1001）
     */
    public TopSubmittersResponse topSubmitters(String dim, String productType, Integer limit) {
        String dimension = Texts.trimmed(dim).map(String::toLowerCase).orElse("week");
        if (!ALLOWED_DIMS.contains(dimension)) {
            throw new IllegalArgumentException("Invalid dim: " + dim + ". Allowed: week, month, quarter");
        }

        LocalDate today = DateRanges.todayUtc();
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

        String scope = Texts.trimmedOrNull(productType);
        List<Map<String, Object>> rows = itemMapper.topSubmitters(new InspectItemMapper.StatsRangeParam(
                DateRanges.startOfDay(start), DateRanges.endOfDayExclusive(today), scope));

        long totalCount = 0L;
        for (Map<String, Object> row : rows) {
            totalCount += RowValues.longOrZero(row, "cnt");
        }

        List<TopSubmittersResponse.Submitter> all = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            long count = RowValues.longOrZero(row, "cnt");
            all.add(TopSubmittersResponse.Submitter.builder()
                    .empNo(RowValues.optStr(row, "emp_no").orElse(null))
                    .empName(RowValues.optStr(row, "emp_name").orElse(null))
                    .deptName(RowValues.optStr(row, "dept_name").orElse(null))
                    .count(count)
                    .share(totalCount > 0 ? round1(count * 100.0 / totalCount) : 0.0)
                    .build());
        }

        // 缺省与非法值（0 / 负数）都退回默认条数
        int max = Optional.ofNullable(limit).filter(value -> value > 0).orElse(DEFAULT_SUBMITTER_LIMIT);
        List<TopSubmittersResponse.Submitter> top = all.size() <= max ? all : new ArrayList<>(all.subList(0, max));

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
     * @return 本期与上期的每日点位；两段长度都是 {@code rangeDays}，缺数据的日期计 0
     */
    private InspectStatsOverviewResponse.DailySeries buildDailySeries(int rangeDays, String productType) {
        LocalDate today = DateRanges.todayUtc();
        LocalDate curStart = today.minusDays(rangeDays - 1L);
        LocalDate prevStart = curStart.minusDays(rangeDays);

        Map<String, Long> curMap = toDateCountMap(itemMapper.dailyUpdates(new InspectItemMapper.StatsRangeParam(
                DateRanges.startOfDay(curStart), DateRanges.endOfDayExclusive(today), productType)));
        Map<String, Long> prevMap = toDateCountMap(itemMapper.dailyUpdates(new InspectItemMapper.StatsRangeParam(
                DateRanges.startOfDay(prevStart), DateRanges.startOfDay(curStart), productType)));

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
            // 日期为空的聚合行直接跳过（理论上不会出现，两库都按日期分组）
            RowValues.optStr(row, "d").ifPresent(date -> map.merge(date, RowValues.longOrZero(row, "cnt"), Long::sum));
        }
        return map;
    }

    /**
     * 季度统计：SQL 只按「年-月」聚合（季度提取在 SQLite / PostgreSQL 间不可移植），
     * 由本方法在 Java 侧折算到季度。
     *
     * <p>「活跃巡检项数」按月去重数累加后再以巡检项总数封顶 —— 月度去重数之和是季度
     * 去重数的上界，封顶后即得该季度有更新的巡检项数。</p>
     *
     * @param totalItems  巡检项总数，用作活跃项数的封顶值
     * @param productType 产品类型筛选；为 null 表示全部
     * @return 按季度升序的统计点（added = 该季度新增巡检项数）
     */
    private List<InspectStatsOverviewResponse.QuarterPoint> buildQuarters(long totalItems, String productType) {
        LocalDate today = DateRanges.todayUtc();
        List<Map<String, Object>> rows = itemMapper.monthlyUpdates(new InspectItemMapper.StatsRangeParam(
                DateRanges.startOfDay(today.minusDays(QUARTER_LOOKBACK_DAYS - 1L)),
                DateRanges.endOfDayExclusive(today),
                productType));

        Map<String, long[]> folded = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            RowValues.optStr(row, "ym").filter(ym -> ym.length() >= 7).ifPresent(ym -> {
                int year = Integer.parseInt(ym.substring(0, 4));
                int month = Integer.parseInt(ym.substring(5, 7));
                String key = year + "Q" + ((month + 2) / 3);
                long[] agg = folded.computeIfAbsent(key, k -> new long[2]);
                agg[0] += RowValues.longOrZero(row, "added");
                agg[1] += RowValues.longOrZero(row, "active_cnt");
            });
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
     * <p><b>「未知」与「真的是 0」必须分开表达</b>：{@code op_report} 里那几个从提交记录
     * 推不出来的指标（目标人数、覆盖率）库里就是 NULL —— 0 表示「确实是 0」，
     * null 表示「未知」，两者不能混为一谈。因此这里全程用 {@link OptionalDouble} 传递：
     * 任一期缺失，则变化量、环比、涨跌方向一并缺失，不会被折算成 0。</p>
     *
     * <p>环比的分母用 {@link #RATIO_EPSILON} 判断「是否等于 0」，不做浮点 {@code ==} 比较 ——
     * 上期是个 1e-300 这种极小数时，直接相除会得到天文数字，比判 0 失败更难排查。</p>
     *
     * @param definition 指标定义（键 / 名称 / 单位 / 口径说明）
     * @param cur        本期行（调用方已保证存在）
     * @param prev       上期行；只有一期数据时为 {@link Optional#empty()}
     * @return 期间对比指标；未知项以 null 输出（DTO 是 JSON 出口，必须可空）
     */
    private OpsComparisonResponse.Metric metric(
            OpsMetricDefinition definition, Map<String, Object> cur, Optional<Map<String, Object>> prev) {
        OptionalDouble current = RowValues.optDouble(cur, definition.key());
        OptionalDouble previous =
                prev.isPresent() ? RowValues.optDouble(prev.get(), definition.key()) : OptionalDouble.empty();

        OptionalDouble change = (current.isPresent() && previous.isPresent())
                ? OptionalDouble.of(round1(current.getAsDouble() - previous.getAsDouble()))
                : OptionalDouble.empty();
        OptionalDouble changePct = (change.isPresent() && isNotZero(previous.getAsDouble()))
                ? OptionalDouble.of(round1(change.getAsDouble() / previous.getAsDouble() * 100.0))
                : OptionalDouble.empty();
        Optional<Boolean> isUp = change.isPresent() ? Optional.of(change.getAsDouble() >= 0) : Optional.empty();

        return OpsComparisonResponse.Metric.builder()
                .key(definition.key())
                .name(definition.name())
                .current(nullable(round1(current)))
                .previous(nullable(round1(previous)))
                .change(nullable(change))
                .changePct(nullable(changePct))
                .isUp(isUp.orElse(null))
                .unit(definition.unit())
                .note(definition.note())
                .build();
    }

    /**
     * 判断一个浮点数在本业务的精度下是否可视为非 0。
     *
     * @param value 待判断的值
     * @return true 表示其绝对值不小于 {@link #RATIO_EPSILON}
     */
    private static boolean isNotZero(double value) {
        return Math.abs(value) >= RATIO_EPSILON;
    }

    /**
     * 保留一位小数；入参缺失时原样返回 {@link OptionalDouble#empty()}。
     *
     * @param value 原始值
     * @return 四舍五入到一位小数后的值
     */
    private static OptionalDouble round1(OptionalDouble value) {
        return value.isPresent() ? OptionalDouble.of(round1(value.getAsDouble())) : OptionalDouble.empty();
    }

    /**
     * 把原始类型 Optional 转成可空的装箱值，供 DTO 字段使用。
     *
     * @param value 原始值
     * @return 装箱后的值；缺失时为 null
     */
    private static Double nullable(OptionalDouble value) {
        return value.isPresent() ? value.getAsDouble() : null;
    }

    /**
     * 单项运营指标的展示定义。
     *
     * @param key  指标键，与 {@code op_report} 的列名一致
     * @param name 展示名称
     * @param unit 单位；无单位时为空串
     * @param note 口径说明，直接展示给使用者
     */
    private record OpsMetricDefinition(String key, String name, String unit, String note) {}

    private List<InspectStatsOverviewResponse.NameValue> toNameValues(List<Map<String, Object>> rows) {
        List<InspectStatsOverviewResponse.NameValue> list = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            list.add(InspectStatsOverviewResponse.NameValue.builder()
                    .name(RowValues.optStr(row, "name").orElse(null))
                    .value(RowValues.longOrZero(row, "cnt"))
                    .build());
        }
        return list;
    }

    private <T> List<T> limit(List<T> list, int max) {
        return list.size() <= max ? list : new ArrayList<>(list.subList(0, max));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
