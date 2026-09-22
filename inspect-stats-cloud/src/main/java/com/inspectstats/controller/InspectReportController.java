package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.service.InspectReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Inspection report controller (no authentication required).
 *
 * <p>Provides single and batch inspection report endpoints.</p>
 *
 * <p><b>已停用（默认不注册为 Bean）：</b>上报入库改由 {@code InspectIngestController} 承担 ——
 * 两者 REST 路径（{@code /api/v1/inspect/report}、{@code /report/batch}）与入参对象
 * （{@code ReportRequest}、{@code BatchReportRequest}）完全一致，端上无需改造，
 * 区别只是入库目标从 V1 流水表改成了看板业务模型。</p>
 *
 * <p><b>为什么用配置开关而不是删注解：</b>{@code @RestController} 同时隐含
 * {@code @ResponseBody}，若直接注释掉它，返回值会被当作视图名而非 JSON，
 * 既有测试与本类行为都会失效。改用 {@code @ConditionalOnProperty} 后，类定义完全不变，
 * 只是默认不参与组件注册，因此不会与 {@code InspectIngestController} 争抢同一路径。</p>
 *
 * <p><b>回退方式：</b>配置 {@code inspect.report.legacy-controller-enabled=true} 即可
 * 切换回本实现（该开关同时会停用 {@code InspectIngestController}，见其类注释）。</p>
 */
@RestController
@RequestMapping("/api/v1/inspect")
@ConditionalOnProperty(name = "inspect.report.legacy-controller-enabled", havingValue = "true")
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
