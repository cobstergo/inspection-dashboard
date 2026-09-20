package com.inspectstats.service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.InspectItemQueryRequest;
import com.inspectstats.dto.InspectItemResponse;
import com.inspectstats.mapper.InspectItemMapper;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * 巡检项明细查询服务，支撑页签三「巡检项基本信息」与页签四「最新更新的巡检项」。
 *
 * <p>两个页签共用同一套查询与映射，区别仅在：页签四按提交时间过滤时间范围、
 * 默认按提交时间倒序。</p>
 */
@Service
public class InspectItemService {

    /** 排序字段白名单：请求参数 -> SQL 列表达式，避免 ORDER BY 注入 */
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
            Map.entry("item_id", "i.item_id"),
            Map.entry("module_name", "m.module_name"),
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
            Map.entry("emp_name", "e.emp_name"));

    private static final String DEFAULT_SORT_ITEMS = "i.item_id";
    private static final String DEFAULT_SORT_RECENT = "r.submit_time";

    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_RECENT_RANGE_DAYS = 14;
    private static final int MAX_DEPT_DEPTH = 12;
    private static final int DEPT_PATH_SEGMENTS = 3;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final InspectItemMapper itemMapper;

    public InspectItemService(InspectItemMapper itemMapper) {
        this.itemMapper = itemMapper;
    }

    /**
     * 页签三：巡检项基本信息（全字段明细）。
     *
     * @param request 查询条件
     * @return 分页结果
     */
    public PageResult<InspectItemResponse> queryItems(InspectItemQueryRequest request) {
        return query(request, false);
    }

    /**
     * 页签四：最新更新的巡检项（按提交时间过滤并倒序）。
     *
     * @param request 查询条件，start_date / end_date 生效
     * @return 分页结果
     */
    public PageResult<InspectItemResponse> queryRecent(InspectItemQueryRequest request) {
        return query(request, true);
    }

    private PageResult<InspectItemResponse> query(InspectItemQueryRequest request, boolean recentOnly) {
        String orderBy = resolveOrderBy(request.getSortBy(), recentOnly);
        String orderDir = "asc".equalsIgnoreCase(request.getSortDir()) ? "ASC" : "DESC";

        String productType = blankToNull(request.getProductType());
        String keyword = buildKeyword(request.getKeyword());

        String startTime = null;
        String endTime = null;
        if (recentOnly) {
            DateRanges.validate(request.getStartDate());
            DateRanges.validate(request.getEndDate());
            startTime = DateRanges.startBound(request.getStartDate(), DEFAULT_RECENT_RANGE_DAYS);
            endTime = DateRanges.endBound(request.getEndDate());
        }

        List<Map<String, Object>> rows =
                itemMapper.queryItems(productType, keyword, startTime, endTime, orderBy, orderDir);

        Map<String, String> deptPaths = buildDepartmentPaths();
        List<InspectItemResponse> all = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            all.add(toItem(row, deptPaths));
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
     */
    private String resolveOrderBy(String sortBy, boolean recentOnly) {
        if (sortBy != null && !sortBy.isBlank()) {
            String column = SORT_COLUMNS.get(sortBy.trim());
            if (column == null) {
                throw new IllegalArgumentException("Unsupported sort_by: '" + sortBy + "'. Allowed: "
                        + String.join(", ", SORT_COLUMNS.keySet()));
            }
            return column;
        }
        return recentOnly ? DEFAULT_SORT_RECENT : DEFAULT_SORT_ITEMS;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /**
     * 关键字统一转小写并包 %，SQL 侧用 LOWER(...) LIKE 匹配（两库通用）。
     */
    private String buildKeyword(String keyword) {
        String trimmed = blankToNull(keyword);
        return trimmed == null ? null : "%" + trimmed.toLowerCase() + "%";
    }

    /**
     * 读取部门表并在 Java 侧重建一至六层路径，避免使用递归 CTE
     * （设计文档 4.8 的递归写法依赖 PostgreSQL 专有语法）。
     *
     * @return dept_id -> 「一层 > 二层 > ...」路径
     */
    private Map<String, String> buildDepartmentPaths() {
        List<Map<String, Object>> depts = itemMapper.findAllDepartments();
        Map<String, String> parentOf = new HashMap<>();
        Map<String, String> nameOf = new HashMap<>();
        for (Map<String, Object> dept : depts) {
            String id = InspectStatsService.mapStr(dept, "dept_id");
            if (id == null) {
                continue;
            }
            parentOf.put(id, InspectStatsService.mapStr(dept, "parent_id"));
            nameOf.put(id, InspectStatsService.mapStr(dept, "dept_name"));
        }

        Map<String, String> paths = new HashMap<>(nameOf.size());
        for (String id : nameOf.keySet()) {
            LinkedList<String> segments = new LinkedList<>();
            String cursor = id;
            int guard = 0;
            while (cursor != null && nameOf.containsKey(cursor) && guard++ < MAX_DEPT_DEPTH) {
                segments.addFirst(nameOf.get(cursor));
                cursor = parentOf.get(cursor);
            }
            paths.put(id, String.join(" > ", segments));
        }
        return paths;
    }

    /**
     * 行列 -> DTO。注意 PostgreSQL 返回 {@link Timestamp}，SQLite 返回 TEXT，
     * 此处统一格式化为 yyyy-MM-dd HH:mm:ss。
     */
    private InspectItemResponse toItem(Map<String, Object> row, Map<String, String> deptPaths) {
        String deptId = InspectStatsService.mapStr(row, "dept_id");
        String deptPathFull = deptId == null ? null : deptPaths.get(deptId);

        return InspectItemResponse.builder()
                .itemId(InspectStatsService.mapStr(row, "item_id"))
                .moduleCode(InspectStatsService.mapStr(row, "module_code"))
                .moduleName(InspectStatsService.mapStr(row, "module_name"))
                .itemNameCn(InspectStatsService.mapStr(row, "item_name_cn"))
                .itemNameEn(InspectStatsService.mapStr(row, "item_name_en"))
                .checkCategory(InspectStatsService.mapStr(row, "check_category"))
                .itemCategory(InspectStatsService.mapStr(row, "item_category"))
                .versionRange(InspectStatsService.mapStr(row, "version_range"))
                .productModel(InspectStatsService.mapStr(row, "product_model"))
                .productType(InspectStatsService.mapStr(row, "product_type"))
                .omrpLink(InspectStatsService.mapStr(row, "omrp_link"))
                .isPush(mapInt(row, "is_push"))
                .onnetCostSeconds(mapDouble(row, "onnet_cost_seconds"))
                .codeLines(mapInt(row, "code_lines"))
                .isActive(mapInt(row, "is_active"))
                .empNo(InspectStatsService.mapStr(row, "emp_no"))
                .empName(InspectStatsService.mapStr(row, "emp_name"))
                .deptName(InspectStatsService.mapStr(row, "dept_name"))
                .deptPath(shortenPath(deptPathFull))
                .deptPathFull(deptPathFull)
                .submitTime(mapTimestamp(row, "submit_time"))
                .build();
    }

    /** 截取部门路径的前三层，与设计文档 6.2「提交人部门：一至三层路径」一致。 */
    private String shortenPath(String fullPath) {
        if (fullPath == null || fullPath.isBlank()) {
            return null;
        }
        String[] segments = fullPath.split(" > ");
        if (segments.length <= DEPT_PATH_SEGMENTS) {
            return fullPath;
        }
        return String.join(" > ", List.of(segments).subList(0, DEPT_PATH_SEGMENTS));
    }

    private Integer mapInt(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number number ? number.intValue() : null;
    }

    private Double mapDouble(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number number ? number.doubleValue() : null;
    }

    private String mapTimestamp(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(TS_FMT);
        }
        String text = v.toString();
        int dot = text.indexOf('.');
        return dot > 0 ? text.substring(0, dot) : text;
    }
}
