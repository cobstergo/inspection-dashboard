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
 * SQL query endpoint (security-restricted).
 *
 * <p>POST /api/v1/query/execute — execute SELECT query</p>
 */
@RestController
@RequestMapping("/api/v1/query")
/**
 * Custom SQL query controller.
 *
 * <p>Provides restricted direct SQL query endpoint.</p>
 */
public class QueryController {

    private static final Logger log = LoggerFactory.getLogger(QueryController.class);

    private final QueryService queryService;

    /**
     * 构造控制器。
     *
     * @param queryService SQL 查询服务，负责安全校验与实际执行
     */
    public QueryController(QueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * Execute query SQL (SELECT only).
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
