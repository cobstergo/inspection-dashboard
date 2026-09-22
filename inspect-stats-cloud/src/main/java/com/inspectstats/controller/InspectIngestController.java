package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.service.InspectIngestService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 巡检结果上报入库接口。
 *
 * <p>REST 路径与入参对象与 {@code InspectReportController} 完全一致，端上上报程序无需改造：</p>
 * <ul>
 *   <li>{@code POST /api/v1/inspect/report} —— 单条上报</li>
 *   <li>{@code POST /api/v1/inspect/report/batch} —— 批量上报</li>
 * </ul>
 *
 * <p>区别在于入库目标：本实现把数据写入运营看板的业务模型
 * （{@code employee} / {@code insp_item} / {@code insp_item_version} / {@code insp_submit_record}），
 * 而不是 V1 的流水表 {@code inspect_generation_records}，使看板能直接展示真实上报数据。
 * 原 {@code InspectReportController} 已停用但保留文件，便于回退。</p>
 *
 * <p>响应结构同样保持兼容：单条返回 {@code track_id / recorded_at / is_duplicate}，
 * 批量返回 {@code total / success / failed / failures}。</p>
 *
 * <p>与 {@code InspectReportController} 共用同一组路径，两者由配置开关
 * {@code inspect.report.legacy-controller-enabled} 二选一：默认走本类；
 * 置为 {@code true} 则回退到 V1 实现。</p>
 */
@RestController
@RequestMapping("/api/v1/inspect")
@ConditionalOnProperty(name = "inspect.report.legacy-controller-enabled",
        havingValue = "false", matchIfMissing = true)
public class InspectIngestController {

    private static final Logger log = LoggerFactory.getLogger(InspectIngestController.class);

    private final InspectIngestService ingestService;

    public InspectIngestController(InspectIngestService ingestService) {
        this.ingestService = ingestService;
    }

    /**
     * 单条上报并入库。
     *
     * @param request     上报报文，含 reporter / inspect_item / generation 三段
     * @param httpRequest 用于读取 {@code X-Request-ID}（幂等判重，必填）
     *                    与 {@code X-Client-ID}（客户端标识，缺省回退到调用方 IP）
     * @return {@code track_id}（由 requestId 确定性推导）、{@code recorded_at}、{@code is_duplicate}
     */
    @PostMapping("/report")
    public ApiResponse<Map<String, Object>> report(
            @Valid @RequestBody ReportRequest request,
            HttpServletRequest httpRequest) {

        String requestId = httpRequest.getHeader("X-Request-ID");
        if (requestId == null || requestId.isBlank()) {
            return ApiResponse.fail(1001, "Missing required header: X-Request-ID");
        }

        String clientId = httpRequest.getHeader("X-Client-ID");
        if (clientId == null || clientId.isBlank()) {
            clientId = httpRequest.getRemoteAddr();
        }

        log.info("Report received: client={}, requestId={}, userId={}, itemId={}, type={}",
                clientId, requestId, request.getReporter().getUserId(),
                request.getInspectItem().getInspectId(), request.getInspectItem().getType());

        InspectIngestService.IngestResult result = ingestService.ingest(clientId, requestId, request);

        return ApiResponse.ok(Map.of(
                "track_id", result.trackId(),
                "recorded_at", result.recordedAt(),
                "is_duplicate", result.isDuplicate()
        ));
    }

    /**
     * 批量上报并入库。
     *
     * <p>逐条独立入库，单条失败不影响其余条目；失败明细回传检查项 ID 与原因。</p>
     *
     * @param batchRequest 批量报文，体内为 reports 数组
     * @param httpRequest  用于读取 {@code X-Request-ID}（必填）与 {@code X-Client-ID}
     * @return {@code total}、{@code success}、{@code failed} 与 {@code failures}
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

        InspectIngestService.BatchResult result = ingestService.ingestBatch(clientId, requestId, batchRequest);

        return ApiResponse.ok(Map.of(
                "total", result.total(),
                "success", result.success(),
                "failed", result.failed(),
                "failures", result.failures()
        ));
    }
}
