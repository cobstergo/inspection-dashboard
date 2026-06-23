package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.QueryRequest;
import com.inspectstats.dto.QueryResponse;
import com.inspectstats.service.QueryService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

/**
 * SQL 查询接口（安全受限）。
 *
 * <p>POST /api/v1/query/execute — 执行 SELECT 查询</p>
 */
@RestController
@RequestMapping("/api/v1/query")
/**
 * 自定义 SQL 查询控制器。
 *
 * <p>提供受限的 SQL 直查接口。</p>
 */
public class QueryController {

    private static final Logger log = LoggerFactory.getLogger(QueryController.class);

    private final QueryService queryService;

    public QueryController(QueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * 执行查询 SQL（仅限 SELECT）。
     *
     * <pre>
     * POST /api/v1/query/execute
     * {
     *   "sql": "SELECT user_id, COUNT(*) AS cnt FROM inspect_generation_records GROUP BY user_id ORDER BY cnt DESC",
     *   "max_rows": 20
     * }
     * </pre>
     */
    @PostMapping("/execute")
    public ApiResponse<QueryResponse> execute(@Valid @RequestBody QueryRequest request) {
        try {
            QueryResponse result = queryService.execute(request.getSql(), request.getMaxRows());
            return ApiResponse.ok(result);
        } catch (IllegalArgumentException e) {
            log.warn("SQL validation failed: {}", e.getMessage());
            return ApiResponse.fail(2001, e.getMessage());
        } catch (Exception e) {
            log.error("SQL execution error", e);
            return ApiResponse.fail(5000, "SQL execution failed: " + e.getMessage());
        }
    }
}
