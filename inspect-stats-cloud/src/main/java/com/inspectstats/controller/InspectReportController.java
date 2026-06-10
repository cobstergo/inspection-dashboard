package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.service.InspectReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 巡检上报控制器。
 *
 * <p>提供地端上报接口：</p>
 * <ul>
 *   <li>POST /api/v1/inspect/report — 单条上报</li>
 *   <li>POST /api/v1/inspect/report/batch — 批量上报（离线补传）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/inspect")
public class InspectReportController {

    private static final Logger log = LoggerFactory.getLogger(InspectReportController.class);

    private final InspectReportService reportService;

    public InspectReportController(InspectReportService reportService) {
        this.reportService = reportService;
    }

    /**
     * 单条巡检项上报。
     */
    @PostMapping("/report")
    public ApiResponse<Map<String, Object>> report(
            @Valid @RequestBody ReportRequest request,
            HttpServletRequest httpRequest) {

        String clientId = (String) httpRequest.getAttribute("clientId");
        String requestId = httpRequest.getHeader("X-Request-ID");

        if (requestId == null || requestId.isBlank()) {
            return ApiResponse.fail(1001, "缺少必填参数: X-Request-ID");
        }

        log.info("收到上报: clientId={}, requestId={}, userId={}, type={}",
                clientId, requestId, request.getReporter().getUserId(),
                request.getInspectItem().getType());

        InspectReportService.ReportResult result = reportService.report(clientId, requestId, request);

        return ApiResponse.ok(Map.of(
                "track_id", result.trackId(),
                "recorded_at", result.recordedAt(),
                "is_duplicate", result.isDuplicate()
        ));
    }

    /**
     * 批量上报（离线补传）。
     */
    @PostMapping("/report/batch")
    public ApiResponse<Map<String, Object>> batchReport(
            @Valid @RequestBody BatchReportRequest batchRequest,
            HttpServletRequest httpRequest) {

        String clientId = (String) httpRequest.getAttribute("clientId");
        String requestId = httpRequest.getHeader("X-Request-ID");

        if (requestId == null || requestId.isBlank()) {
            return ApiResponse.fail(1001, "缺少必填参数: X-Request-ID");
        }

        log.info("收到批量上报: clientId={}, count={}", clientId, batchRequest.getReports().size());

        InspectReportService.BatchReportResult result =
                reportService.batchReport(clientId, requestId, batchRequest);

        return ApiResponse.ok(Map.of(
                "total", result.total(),
                "success", result.success(),
                "failed", result.failed(),
                "failures", result.failures()
        ));
    }
}
