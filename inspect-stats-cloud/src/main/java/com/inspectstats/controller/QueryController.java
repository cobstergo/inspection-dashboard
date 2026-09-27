package com.inspectstats.controller;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.ErrorCodes;
import com.inspectstats.dto.QueryRequest;
import com.inspectstats.dto.QueryResponse;
import com.inspectstats.service.QueryService;

/**
 * Custom SQL query controller (security-restricted).
 *
 * <p>POST /api/v1/query/execute — runs a single SELECT / WITH statement after the
 * validation performed by {@link QueryService}.</p>
 */
@RestController
@RequestMapping("/api/v1/query")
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
     *   "sql": "SELECT emp_no, COUNT(*) AS cnt FROM insp_submit_record GROUP BY emp_no ORDER BY cnt DESC",
     *   "max_rows": 20
     * }
     * </pre>
     *
     * <p>Failures are converted here rather than propagated: the endpoint always answers
     * with the standard envelope.</p>
     *
     * @param request validated request body holding {@code sql} and {@code max_rows}
     * @return the query result; on failure a response carrying 2001 (statement rejected by
     *         validation) or 5000 (execution error) instead of the data
     */
    @PostMapping("/execute")
    public ApiResponse<QueryResponse> execute(@Valid @RequestBody QueryRequest request) {
        try {
            QueryResponse result = queryService.execute(request.getSql(), request.getMaxRows());
            return ApiResponse.ok(result);
        } catch (IllegalArgumentException e) {
            log.warn("SQL validation failed: {}", e.getMessage());
            return ApiResponse.fail(ErrorCodes.QUERY_REJECTED, e.getMessage());
        } catch (Exception e) {
            log.error("SQL execution error", e);
            return ApiResponse.fail(ErrorCodes.INTERNAL_ERROR, "SQL execution failed: " + e.getMessage());
        }
    }
}
