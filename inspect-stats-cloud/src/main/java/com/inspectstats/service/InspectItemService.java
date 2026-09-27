package com.inspectstats.service;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.PageResult;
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
 * <p>行数据的读取一律走 {@link #optStr} / {@link #optInt} / {@link #optDouble} /
 * {@link #optTimestamp}，拿不到就是 {@link Optional#empty()}；只有两个地方显式落回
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
            Map.entry("module_name", "md.dept_name"),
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
     * 读取部门表并在 Java 侧重建一至六层路径，避免使用递归 CTE
     * （设计文档 4.8 的递归写法依赖 PostgreSQL 专有语法）。
     *
     * <p>只有「有编码且有名称」的部门才进入路径计算：缺名称的节点会让路径断在这里，
     * 而不是拼出一个带 {@code null} 的层级串。</p>
     *
     * @return dept_id -> 「一层 > 二层 > ...」路径
     */
    private Map<String, String> buildDepartmentPaths() {
        List<Map<String, Object>> depts = itemMapper.findAllDepartments();
        Map<String, String> parentOf = new HashMap<>();
        Map<String, String> nameOf = new HashMap<>();
        for (Map<String, Object> dept : depts) {
            Optional<String> id = optStr(dept, "dept_id");
            Optional<String> name = optStr(dept, "dept_name");
            if (id.isEmpty() || name.isEmpty()) {
                continue;
            }
            // 根节点没有上级，这里不写进 parentOf —— 取不到就是 Optional.empty()，路径自然到头
            optStr(dept, "parent_id").ifPresent(parentId -> parentOf.put(id.get(), parentId));
            nameOf.put(id.get(), name.get());
        }

        Map<String, String> paths = new HashMap<>(nameOf.size());
        for (String id : nameOf.keySet()) {
            LinkedList<String> segments = new LinkedList<>();
            Optional<String> cursor = Optional.of(id);
            int guard = 0;
            while (cursor.isPresent() && guard++ < MAX_DEPT_DEPTH) {
                Optional<String> name = cursor.map(nameOf::get);
                if (name.isEmpty()) {
                    break;
                }
                segments.addFirst(name.get());
                cursor = cursor.map(parentOf::get);
            }
            paths.put(id, String.join(" > ", segments));
        }
        return paths;
    }

    /**
     * 行列 -> DTO。注意 PostgreSQL 返回 {@link Timestamp}，SQLite 返回 TEXT，
     * 此处统一格式化为 yyyy-MM-dd HH:mm:ss。
     *
     * <p>DTO 字段保持可空：前端需要靠 {@code null} 区分「没有这个值」，
     * 因此每个字段都在这里显式 {@code orElse(null)}。</p>
     */
    private InspectItemResponse toItem(Map<String, Object> row, Map<String, String> deptPaths) {
        Optional<String> deptPathFull = optStr(row, "dept_id")
                .map(deptPaths::get)
                .filter(path -> Texts.trimmed(path).isPresent());

        return InspectItemResponse.builder()
                .itemId(optStr(row, "item_id").orElse(null))
                .moduleCode(optStr(row, "module_code").orElse(null))
                .moduleName(optStr(row, "module_name").orElse(null))
                .itemNameCn(optStr(row, "item_name_cn").orElse(null))
                .itemNameEn(optStr(row, "item_name_en").orElse(null))
                .checkCategory(optStr(row, "check_category").orElse(null))
                .itemCategory(optStr(row, "item_category").orElse(null))
                .versionRange(optStr(row, "version_range").orElse(null))
                .productModel(optStr(row, "product_model").orElse(null))
                .productType(optStr(row, "product_type").orElse(null))
                .omrpLink(optStr(row, "omrp_link").orElse(null))
                .isPush(optInt(row, "is_push").orElse(null))
                .onnetCostSeconds(optDouble(row, "onnet_cost_seconds").orElse(null))
                .codeLines(optInt(row, "code_lines").orElse(null))
                .isActive(optInt(row, "is_active").orElse(null))
                .empNo(optStr(row, "emp_no").orElse(null))
                .empName(optStr(row, "emp_name").orElse(null))
                .deptName(optStr(row, "dept_name").orElse(null))
                .deptPath(shortenPath(deptPathFull).orElse(null))
                .deptPathFull(deptPathFull.orElse(null))
                .submitTime(optTimestamp(row, "submit_time").orElse(null))
                .build();
    }

    /** 截取部门路径的前三层，与设计文档 6.2「提交人部门：一至三层路径」一致。 */
    private Optional<String> shortenPath(Optional<String> fullPath) {
        return fullPath.map(path -> {
            String[] segments = path.split(" > ");
            return segments.length <= DEPT_PATH_SEGMENTS
                    ? path
                    : String.join(" > ", List.of(segments).subList(0, DEPT_PATH_SEGMENTS));
        });
    }

    // ---- 行列取值：行与列都可能缺失，统一折叠成 Optional ----

    private Optional<Object> optValue(Map<String, Object> row, String key) {
        return Optional.ofNullable(row).map(r -> r.get(key)).filter(Objects::nonNull);
    }

    private Optional<String> optStr(Map<String, Object> row, String key) {
        return optValue(row, key).map(Object::toString);
    }

    private Optional<Integer> optInt(Map<String, Object> row, String key) {
        return optValue(row, key)
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::intValue);
    }

    private Optional<Double> optDouble(Map<String, Object> row, String key) {
        return optValue(row, key)
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::doubleValue);
    }

    /**
     * 取时间列并统一格式化。
     *
     * <p>PostgreSQL 返回 {@link Timestamp}，SQLite 返回 TEXT（可能带小数秒），
     * 两者都归一到 {@code yyyy-MM-dd HH:mm:ss}。</p>
     */
    private Optional<String> optTimestamp(Map<String, Object> row, String key) {
        return optValue(row, key).map(value -> {
            if (value instanceof Timestamp ts) {
                return ts.toLocalDateTime().format(TS_FMT);
            }
            String text = value.toString();
            int dot = text.indexOf('.');
            return dot > 0 ? text.substring(0, dot) : text;
        });
    }
}
