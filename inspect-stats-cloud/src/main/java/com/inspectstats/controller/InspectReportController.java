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
 * Inspection report controller (no authentication required).
 *
 * <p>Provides single and batch inspection report endpoints.</p>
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
     * Single inspection report.
     *
     * @param request     report body containing reporter, inspect item, generation info
     * @param httpRequest HTTP request for extracting X-Request-ID and X-Client-ID headers
     * @return track_id, recorded_at, and is_duplicate
     */
    @PostMapping("/report")
    public ApiResponse<Map<String, Object>> report(
            @Valid @RequestBody ReportRequest request,
            HttpServletRequest httpRequest) {

        String requestId = httpRequest.getHeader("X-Request-ID");
        if (requestId == null || requestId.isBlank()) {
            return ApiResponse.fail(1001, "Missing required header: X-Request-ID");
        }

        // Use client IP as identifier
        String clientId = httpRequest.getHeader("X-Client-ID");
        if (clientId == null || clientId.isBlank()) {
            clientId = httpRequest.getRemoteAddr();
        }

        log.info("Report received: client={}, requestId={}, userId={}, type={}",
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
     * Batch inspection report.
     *
     * @param batchRequest batch report body containing multiple report entries
     * @param httpRequest  HTTP request for extracting X-Request-ID and X-Client-ID headers
     * @return total, success, failed counts and failure details
     */
    @PostMapping("/report/batch")
    public ApiResponse<Map<String, Object>> batchReport(
            @Valid @RequestBody BatchReportRequest batchRequest,
            HttpServletRequest httpRequest) {

        String requestId = httpRequest.getHeader("X-Request-ID");
        if (requestId == null || requestId.isBlank()) {
            return ApiResponse.fail(1001, "Missing required header: X-Request-ID");
        }

        String clientId = httpRequest.getHeader("X-Client-ID");
        if (clientId == null || clientId.isBlank()) {
            clientId = httpRequest.getRemoteAddr();
        }

        log.info("Batch report received: client={}, count={}", clientId, batchRequest.getReports().size());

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
