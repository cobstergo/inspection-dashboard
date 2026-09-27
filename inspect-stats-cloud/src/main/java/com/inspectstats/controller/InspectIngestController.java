package com.inspectstats.controller;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.ErrorCodes;
import com.inspectstats.common.Texts;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.service.InspectIngestService;

/**
 * 巡检结果上报入库接口。
 *
 * <p>REST 路径与入参对象保持稳定，端上上报程序无需改造：</p>
 * <ul>
 *   <li>{@code POST /api/v1/inspect/report} —— 单条上报</li>
 *   <li>{@code POST /api/v1/inspect/report/batch} —— 批量上报</li>
 * </ul>
 *
 * <p>入库目标是运营看板的业务模型
 * （{@code employee} / {@code insp_item} / {@code insp_submit_record}），
 * 使看板能直接展示真实上报数据。</p>
 *
 * <p>响应结构：单条返回 {@code track_id / recorded_at / is_duplicate}，
 * 批量返回 {@code total / success / failed / failures}。</p>
 */
@RestController
@RequestMapping("/api/v1/inspect")
public class InspectIngestController {

    private static final Logger log = LoggerFactory.getLogger(InspectIngestController.class);

    /**
     * {@code X-Request-ID} 的最大长度。
     *
     * <p>取值来自落库位置：它被写进 {@code insp_submit_record.remark}，
     * PostgreSQL 那一列是 {@code VARCHAR(255)}。超长值在 SQLite 上会悄悄存进去、
     * 到了 PostgreSQL 才报错，因此在入口就挡住，两种库行为一致。</p>
     */
    private static final int MAX_REQUEST_ID_LENGTH = 255;

    /** 超长请求 ID 的统一提示 */
    private static final String TOO_LONG_REQUEST_ID =
            "X-Request-ID must not exceed " + MAX_REQUEST_ID_LENGTH + " characters";

    private final InspectIngestService ingestService;

    /**
     * 构造控制器。
     *
     * @param ingestService 上报入库服务，负责幂等判重、巡检项占位登记与提交记录落库
     */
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
            @Valid @RequestBody ReportRequest request, HttpServletRequest httpRequest) {

        Optional<String> requestId = requestIdOf(httpRequest);
        if (requestId.isEmpty()) {
            return ApiResponse.fail(ErrorCodes.BAD_REQUEST, "Missing required header: X-Request-ID");
        }
        if (requestId.get().length() > MAX_REQUEST_ID_LENGTH) {
            return ApiResponse.fail(ErrorCodes.BAD_REQUEST, TOO_LONG_REQUEST_ID);
        }
        String clientId = clientIdOf(httpRequest);

        log.info(
                "Report received: client={}, requestId={}, userId={}, itemId={}, type={}",
                clientId,
                requestId.get(),
                request.getReporter().getUserId(),
                request.getInspectItem().getInspectId(),
                request.getInspectItem().getType());

        InspectIngestService.IngestResult result = ingestService.ingest(clientId, requestId.get(), request);

        return ApiResponse.ok(Map.of(
                "track_id", result.trackId(),
                "recorded_at", result.recordedAt(),
                "is_duplicate", result.isDuplicate()));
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
            @Valid @RequestBody BatchReportRequest batchRequest, HttpServletRequest httpRequest) {

        Optional<String> requestId = requestIdOf(httpRequest);
        if (requestId.isEmpty()) {
            return ApiResponse.fail(ErrorCodes.BAD_REQUEST, "Missing required header: X-Request-ID");
        }
        if (requestId.get().length() > MAX_REQUEST_ID_LENGTH) {
            return ApiResponse.fail(ErrorCodes.BAD_REQUEST, TOO_LONG_REQUEST_ID);
        }
        String clientId = clientIdOf(httpRequest);

        log.info(
                "Batch report received: client={}, count={}",
                clientId,
                reportsOf(batchRequest).size());

        InspectIngestService.BatchResult result = ingestService.ingestBatch(clientId, requestId.get(), batchRequest);

        return ApiResponse.ok(Map.of(
                "total", result.total(),
                "success", result.success(),
                "failed", result.failed(),
                "failures", result.failures()));
    }

    /**
     * 读取 {@code X-Request-ID}：缺失与全空白都视为「没有」，由调用方决定如何拒绝。
     *
     * @param httpRequest 当前请求
     * @return 归一化后的请求 ID
     */
    private Optional<String> requestIdOf(HttpServletRequest httpRequest) {
        return Texts.trimmed(httpRequest.getHeader("X-Request-ID"));
    }

    /**
     * 读取 {@code X-Client-ID}；没带就退化为调用方 IP，保证日志里总有可辨识的来源。
     *
     * @param httpRequest 当前请求
     * @return 客户端标识
     */
    private String clientIdOf(HttpServletRequest httpRequest) {
        return Texts.trimmed(httpRequest.getHeader("X-Client-ID")).orElseGet(httpRequest::getRemoteAddr);
    }

    /**
     * 批量报文的条目列表；{@code reports} 缺失时按空批次处理，避免在 size() 上抛 NPE。
     *
     * @param batchRequest 批量报文
     * @return 条目列表，永不为 null
     */
    private List<ReportRequest> reportsOf(BatchReportRequest batchRequest) {
        return Optional.ofNullable(batchRequest.getReports()).orElseGet(List::of);
    }
}
