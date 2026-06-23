package com.inspectstats.service;

import com.inspectstats.cache.*;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 巡检上报服务，处理地端上报请求。
 *
 * <p>请求处理流程（按设计文档 10.4）：</p>
 * <ol>
 *   <li>RateLimiter 限流检查（基于客户端 IP）</li>
 *   <li>TypeDictCache 巡检类型校验</li>
 *   <li>IdempotencyCache 幂等去重</li>
 *   <li>业务处理 → 写入 records 表</li>
 * </ol>
 */
@Service
/**
 * 巡检上报服务。
 *
 * <p>处理单条和批量上报请求，包含幂等校验和限流逻辑。</p>
 */
public class InspectReportService {

    private static final Logger log = LoggerFactory.getLogger(InspectReportService.class);

    private final InspectGenerationRecordMapper recordMapper;
    private final RateLimiter rateLimiter;
    private final IdempotencyCache idempotencyCache;
    private final TypeDictCache typeDictCache;

    public InspectReportService(InspectGenerationRecordMapper recordMapper,
                                RateLimiter rateLimiter,
                                IdempotencyCache idempotencyCache,
                                TypeDictCache typeDictCache) {
        this.recordMapper = recordMapper;
        this.rateLimiter = rateLimiter;
        this.idempotencyCache = idempotencyCache;
        this.typeDictCache = typeDictCache;
    }

    /**
     * 处理单条巡检上报。
     */
    @Transactional
    /**
     * 处理单条巡检上报。
     *
     * @param clientId  客户端标识（用于限流）
     * @param requestId 请求 ID（用于幂等校验）
     * @param request   上报请求体
     * @return 上报结果（trackId + 是否重复）
     */
    public ReportResult report(String clientId, String requestId, ReportRequest request) {
        // ---- 步骤1: 限流检查 ----
        if (!rateLimiter.isAllowed(clientId)) {
            log.warn("Client {} rate limited", clientId);
            throw BusinessException.rateLimited(clientId);
        }

        // ---- 步骤2: 巡检类型校验 ----
        String inspectType = request.getInspectItem().getType();
        if (!typeDictCache.isValid(inspectType)) {
            String category = typeDictCache.getCategory(inspectType);
            if (category == null) {
                throw BusinessException.invalidType(inspectType + "（类型不存在）");
            } else {
                throw BusinessException.invalidType(inspectType + "（类型已禁用）");
            }
        }

        // ---- 步骤3: 幂等检查（缓存层） ----
        String trackId = generateTrackId();
        Optional<String> existingTrackId = idempotencyCache.checkAndRecord(requestId, trackId);
        if (existingTrackId.isPresent()) {
            log.info("Request {} duplicate (cache hit), existing trackId: {}", requestId, existingTrackId);
            return new ReportResult(existingTrackId.get(), LocalDateTime.now().toString(), true);
        }

        // ---- 步骤4: 业务处理（写入 DB） ----
        InspectGenerationRecord record = buildRecord(clientId, requestId, trackId, request);
        record.setRecordedAt(LocalDateTime.now());
        if (record.getCodeLines() == null) record.setCodeLines(0);

        try {
            recordMapper.insert(record);
            log.info("Report success: trackId={}, userId={}, type={}, lines={}",
                    trackId, record.getUserId(), record.getInspectType(), record.getCodeLines());
        } catch (DuplicateKeyException e) {
            // DB 层唯一约束兜底：request_id 重复
            String msg = e.getMessage();
            if (msg != null && (msg.contains("request_id") || msg.contains("UNIQUE"))) {
                log.info("Request {} DB idempotency fallback triggered", requestId);
                InspectGenerationRecord existing = recordMapper.findByRequestId(requestId);
                if (existing != null) {
                    return new ReportResult(existing.getTrackId(),
                            existing.getRecordedAt() != null ? existing.getRecordedAt().toString() : "", true);
                }
            }
            throw e;
        }

        return new ReportResult(trackId, record.getRecordedAt() != null ? record.getRecordedAt().toString() : "", false);
    }

    /**
     * 批量上报。
     */
    @Transactional
    /**
     * 批量巡检上报。
     *
     * @param clientId     客户端标识（用于限流）
     * @param requestId    请求 ID（用于幂等校验）
     * @param batchRequest 批量上报请求体
     * @return 批量处理结果（总数 / 成功 / 失败明细）
     */
    public BatchReportResult batchReport(String clientId, String requestId, BatchReportRequest batchRequest) {
        int total = batchRequest.getReports().size();
        int success = 0;
        List<FailureItem> failures = new ArrayList<>();

        for (int i = 0; i < total; i++) {
            ReportRequest req = batchRequest.getReports().get(i);
            String subRequestId = requestId + "-" + i;
            try {
                report(clientId, subRequestId, req);
                success++;
            } catch (BusinessException e) {
                failures.add(new FailureItem(
                        req.getInspectItem().getInspectId(),
                        e.getCode() + ": " + e.getMessage()
                ));
            } catch (Exception e) {
                failures.add(new FailureItem(
                        req.getInspectItem().getInspectId(),
                        "5000: " + e.getMessage()
                ));
            }
        }

        return new BatchReportResult(total, success, failures.size(), failures);
    }

    private InspectGenerationRecord buildRecord(String clientId, String requestId,
                                                 String trackId, ReportRequest req) {
        ReportRequest.ReporterInfo reporter = req.getReporter();
        ReportRequest.InspectItemInfo item = req.getInspectItem();
        ReportRequest.GenerationInfo gen = req.getGeneration();

        LocalDateTime generatedAt = parseIso8601(gen.getGeneratedAt());

        String category = item.getCategory();
        if (category == null || category.isBlank()) {
            category = typeDictCache.getCategory(item.getType());
        }

        return InspectGenerationRecord.builder()
                .trackId(trackId)
                .inspectId(item.getInspectId())
                .requestId(requestId)
                .userId(reporter.getUserId())
                .userName(null)
                .team(null)
                .department(null)
                .pdu(null)
                .inspectType(item.getType())
                .inspectTarget(item.getTarget())
                .targetFriendlyName(item.getTargetFriendlyName())
                .category(category)
                .omrpAddress(item.getOmrpAddress())
                .responsibilityArea(item.getResponsibilityArea())
                .parameters(item.getParameters() != null ? mapToJson(item.getParameters()) : null)
                .templateName(gen.getTemplateName())
                .templateVersion(gen.getTemplateVersion())
                .cliVersion(gen.getCliVersion())
                .clientId(clientId)
                .sourceIp(gen.getSourceIp())
                .hostname(gen.getHostname())
                .codeLines(gen.getCodeLines())
                .generatedAt(generatedAt)
                .build();
    }

    private LocalDateTime parseIso8601(String isoStr) {
        if (isoStr == null || isoStr.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return ZonedDateTime.parse(isoStr, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toLocalDateTime();
        } catch (Exception e) {
            return LocalDateTime.parse(isoStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        }
    }

    @SuppressWarnings("unchecked")
    private String mapToJson(Map<String, Object> map) {
        if (map == null || map.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (var entry : map.entrySet()) {
            if (!first) sb.append(",");
            sb.append("\"").append(escapeJson(entry.getKey())).append("\":");
            Object v = entry.getValue();
            if (v instanceof String) {
                sb.append("\"").append(escapeJson((String) v)).append("\"");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append("\"").append(escapeJson(String.valueOf(v))).append("\"");
            }
            first = false;
        }
        sb.append("}");
        return sb.toString();
    }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String generateTrackId() {
        return "trk-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public record ReportResult(String trackId, String recordedAt, boolean isDuplicate) {}
    public record BatchReportResult(int total, int success, int failed, List<FailureItem> failures) {}
    public record FailureItem(String inspectId, String reason) {}
}
