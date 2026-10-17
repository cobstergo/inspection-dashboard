package com.inspectstats.service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.PageResult;
import com.inspectstats.common.RowValues;
import com.inspectstats.common.Texts;
import com.inspectstats.dto.InspectItemQueryRequest;
import com.inspectstats.dto.InspectItemResponse;
import com.inspectstats.mapper.InspectItemMapper;

/**
 * 巡检项明细查询服务，支撑页签三「巡检项基本信息」与页签四「最新更新的巡检项」。
 *
 * <p>两个页签共用同一套查询与映射，区别仅在：页签四按提交时间过滤时间范围、
 * 默认按提交时间倒序。</p>
 *
 * <p><b>空值约定</b></p>
 * <p>行数据的读取一律走 {@link RowValues}（{@code optStr / optInt / optDouble}）
 * 与 {@link #optTimestamp}，拿不到就是 {@link Optional#empty()}；只有两个地方显式落回
 * {@code null}：</p>
 * <ul>
 *   <li><b>传给 MyBatis 的参数</b> —— {@code <if test="productType != null">} 判断的是
 *       {@code null}，因此用 {@link Texts#trimmedOrNull} 归一化</li>
 *   <li><b>DTO 字段</b> —— JSON 契约要求缺失字段输出 {@code null}（前端据此显示 {@code -}），
 *       所以在这一层写 {@code orElse(null)}，把「故意留空」显式写出来</li>
 * </ul>
 */
@Service
public class InspectItemService {
    /** 排序字段白名单：请求参数 -> SQL 列表达式，避免 ORDER BY 注入 */
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
            Map.entry("item_id", "i.item_id"),
            Map.entry("dept_name", "i.dept_name"),
            Map.entry("item_name_cn", "i.item_name_cn"),
            Map.entry("item_name_en", "i.item_name_en"),
            Map.entry("check_category", "i.check_category"),
            Map.entry("item_category", "i.item_category"),
            Map.entry("version_range", "i.version_range"),
            Map.entry("product_model", "i.product_model"),
            Map.entry("product_type", "i.product_type"),
            Map.entry("is_push", "i.is_push"),
            Map.entry("onnet_cost_seconds", "i.onnet_cost_seconds"),
            Map.entry("code_lines", "i.code_lines"),
            Map.entry("submit_time", "r.submit_time"),
            Map.entry("emp_name", "e.emp_name"),
            Map.entry("emp_dept_name", "e.dept_name"));

    private static final String DEFAULT_SORT_ITEMS = "i.item_id";
    private static final String DEFAULT_SORT_RECENT = "r.submit_time";

    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_RECENT_RANGE_DAYS = 14;

    private final InspectItemMapper itemMapper;

    /**
     * 构造服务。
     *
     * @param itemMapper 巡检项明细查询 Mapper
     */
    public InspectItemService(InspectItemMapper itemMapper) {
        this.itemMapper = itemMapper;
    }

    /**
     * 页签三：巡检项基本信息（全字段明细）。
     *
     * @param request 查询条件；{@code sortBy} 走白名单，{@code pageSize} 上限 200
     * @return 分页结果；页码越界时 {@code records} 为空列表
     * @throws IllegalArgumentException {@code sortBy} 不在白名单内时抛出（错误码 1001）
     */
    public PageResult<InspectItemResponse> queryItems(InspectItemQueryRequest request) {
        return query(request, false);
    }

    /**
     * 页签四：最新更新的巡检项（按提交时间过滤并倒序）。
     *
     * @param request 查询条件，start_date / end_date 生效
     * @return 分页结果；日期缺省时回退近 {@value #DEFAULT_RECENT_RANGE_DAYS} 天
     * @throws IllegalArgumentException 日期格式不是 {@code yyyy-MM-dd}，或 {@code sortBy}
     *         不在白名单内时抛出（错误码 1001）
     */
    public PageResult<InspectItemResponse> queryRecent(InspectItemQueryRequest request) {
        return query(request, true);
    }

    private PageResult<InspectItemResponse> query(InspectItemQueryRequest request, boolean recentOnly) {
        String orderBy = resolveOrderBy(request.getSortBy(), recentOnly);
        String orderDir = "asc".equalsIgnoreCase(request.getSortDir()) ? "ASC" : "DESC";

        // 下面两个值都会作为 MyBatis 参数（<if test="x != null">），因此必须显式落回 null
        String productType = Texts.trimmedOrNull(request.getProductType());
        String keyword = buildKeyword(request.getKeyword());

        String startTime = null;
        String endTime = null;
        if (recentOnly) {
            DateRanges.validate(request.getStartDate());
            DateRanges.validate(request.getEndDate());
            startTime = DateRanges.startBound(request.getStartDate(), DEFAULT_RECENT_RANGE_DAYS);
            endTime = DateRanges.endBound(request.getEndDate());
        }

        List<Map<String, Object>> rows = itemMapper.queryItems(
                new InspectItemMapper.ItemQueryParam(productType, keyword, startTime, endTime, orderBy, orderDir));

        List<InspectItemResponse> all = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            all.add(toItem(row));
        }

        // 与既有 StatsService.detail() 保持一致：内存分页，规避两库分页方言差异
        int page = Math.max(1, request.getPage());
        int pageSize = Math.min(Math.max(1, request.getPageSize()), MAX_PAGE_SIZE);
        int from = (page - 1) * pageSize;
        List<InspectItemResponse> records = from >= all.size()
                ? List.of()
                : new ArrayList<>(all.subList(from, Math.min(from + pageSize, all.size())));

        return PageResult.of(all.size(), page, pageSize, records);
    }

    /**
     * 解析排序字段；未指定时，页签三按检查项ID、页签四按提交时间。
     *
     * <p>白名单之外的取值直接报错而不是回退默认值 —— 静默回退会让调用方以为排序生效了。</p>
     *
     * @param sortBy     请求里的排序字段，可为 null / 空白
     * @param recentOnly 是否为页签四（决定默认排序字段）
     * @return 白名单里的 SQL 列表达式
     * @throws IllegalArgumentException 取值不在白名单内
     */
    private String resolveOrderBy(String sortBy, boolean recentOnly) {
        Optional<String> requested = Texts.trimmed(sortBy);
        if (requested.isEmpty()) {
            return recentOnly ? DEFAULT_SORT_RECENT : DEFAULT_SORT_ITEMS;
        }
        return Optional.ofNullable(SORT_COLUMNS.get(requested.get()))
                .orElseThrow(() -> new IllegalArgumentException("Unsupported sort_by: '" + requested.get()
                        + "'. Allowed: " + String.join(", ", SORT_COLUMNS.keySet())));
    }

    /**
     * 关键字统一转小写并包 %，SQL 侧用 LOWER(...) LIKE 匹配（两库通用）。
     *
     * @param keyword 原始关键字，可为 null / 空白
     * @return 通配串；没有关键字时返回 null（MyBatis 据此跳过该条件）
     */
    private String buildKeyword(String keyword) {
        return Texts.trimmed(keyword)
                .map(trimmed -> "%" + trimmed.toLowerCase() + "%")
                .orElse(null);
    }

    /**
     * 行列 -> DTO。
     *
     * <p>数值列用 {@link RowValues#intOrNull} / {@link RowValues#doubleOrNull}：DTO 是 JSON 的
     * 出口，字段必须可空（前端靠 {@code null} 与 {@code 0} 的区别决定显示空白还是 0），
     * 所以在这里显式装箱，而不是让 {@code OptionalInt} 一路上浮到 DTO。</p>
     *
     * <p>两个部门都直接来自结果行，不需要再查表或拼路径：
     * {@code dept_name} 是巡检项所属部门，{@code emp_dept_name} 是最新提交人所在部门。</p>
     *
     * <p>时间列注意 PostgreSQL 返回 {@link Timestamp}、SQLite 返回 TEXT，
     * 统一格式化为 {@code yyyy-MM-dd HH:mm:ss}。</p>
     *
     * @param row 结果行
     * @return 明细行 DTO；字段缺失时为 null
     */
    private InspectItemResponse toItem(Map<String, Object> row) {
        return InspectItemResponse.builder()
                .itemId(RowValues.optStr(row, "item_id").orElse(null))
                .deptId(RowValues.optStr(row, "dept_id").orElse(null))
                .deptName(RowValues.optStr(row, "dept_name").orElse(null))
                .itemNameCn(RowValues.optStr(row, "item_name_cn").orElse(null))
                .itemNameEn(RowValues.optStr(row, "item_name_en").orElse(null))
                .checkCategory(RowValues.optStr(row, "check_category").orElse(null))
                .itemCategory(RowValues.optStr(row, "item_category").orElse(null))
                .versionRange(RowValues.optStr(row, "version_range").orElse(null))
                .productModel(RowValues.optStr(row, "product_model").orElse(null))
                .productType(RowValues.optStr(row, "product_type").orElse(null))
                .omrpLink(RowValues.optStr(row, "omrp_link").orElse(null))
                .isPush(RowValues.intOrNull(row, "is_push"))
                .onnetCostSeconds(RowValues.doubleOrNull(row, "onnet_cost_seconds"))
                .codeLines(RowValues.intOrNull(row, "code_lines"))
                .isActive(RowValues.intOrNull(row, "is_active"))
                .empNo(RowValues.optStr(row, "emp_no").orElse(null))
                .empName(RowValues.optStr(row, "emp_name").orElse(null))
                .empDeptName(RowValues.optStr(row, "emp_dept_name").orElse(null))
                .submitTime(optTimestamp(row, "submit_time").orElse(null))
                .build();
    }

    /**
     * 取时间列并统一格式化。
     *
     * <p>PostgreSQL 返回 {@link Timestamp}，SQLite 返回 TEXT（可能带小数秒），
     * 两者都归一到 {@code yyyy-MM-dd HH:mm:ss}。</p>
     *
     * @param row 结果行
     * @param key 列名
     * @return 格式化后的时间字符串；缺失时为 {@link Optional#empty()}
     */
    private Optional<String> optTimestamp(Map<String, Object> row, String key) {
        return RowValues.opt(row, key).map(value -> {
            if (value instanceof Timestamp ts) {
                return DateRanges.formatTimestamp(ts.toLocalDateTime());
            }
            String text = value.toString();
            int dot = text.indexOf('.');
            return dot > 0 ? text.substring(0, dot) : text;
        });
    }
}
