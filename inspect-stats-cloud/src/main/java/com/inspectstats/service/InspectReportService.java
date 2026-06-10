package com.inspectstats.service;

import com.inspectstats.cache.*;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.repository.InspectGenerationRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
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
 *   <li>AuthCache 认证（由 Filter 完成）</li>
 *   <li>RateLimiter 限流检查</li>
 *   <li>TypeDictCache 巡检类型校验</li>
 *   <li>IdempotencyCache 幂等去重</li>
 *   <li>业务处理 → 写入 records 表</li>
 * </ol>
 */
@Service
public class InspectReportService {

    private static final Logger log = LoggerFactory.getLogger(InspectReportService.class);

    private final InspectGenerationRecordRepository recordRepo;
    private final RateLimiter rateLimiter;
    private final IdempotencyCache idempotencyCache;
    private final TypeDictCache typeDictCache;

    public InspectReportService(InspectGenerationRecordRepository recordRepo,
                                RateLimiter rateLimiter,
                                IdempotencyCache idempotencyCache,
                                TypeDictCache typeDictCache) {
        this.recordRepo = recordRepo;
        this.rateLimiter = rateLimiter;
        this.idempotencyCache = idempotencyCache;
        this.typeDictCache = typeDictCache;
    }

    /**
     * 处理单条巡检上报。
     *
     * @param clientId  客户端 ID（从 Token 解析，由 Filter 传入）
     * @param requestId X-Request-ID（幂等键）
     * @param request   上报请求体
     * @return 处理结果，包含 track_id
     */
    @Transactional
    public ReportResult report(String clientId, String requestId, ReportRequest request) {
        // ---- 步骤1: 限流检查 ----
        if (!rateLimiter.isAllowed(clientId)) {
            log.warn("客户端 {} 请求频率超限", clientId);
            throw BusinessException.rateLimited(clientId);
        }

        // ---- 步骤2: 巡检类型校验 ----
        String inspectType = request.getInspectItem().getType();
        if (!typeDictCache.isValid(inspectType)) {
            // 尝试获取分类来区分是"类型不存在"还是"已禁用"
            String category = typeDictCache.getCategory(inspectType);
            if (category == null) {
                throw BusinessException.invalidType(inspectType + "（类型不存在）");
            } else {
                throw BusinessException.invalidType(inspectType + "（类型已禁用）");
            }
        }

        // ---- 步骤3: 幂等检查（缓存层） ----
        String trackId = generateTrackId();
        String existingTrackId = idempotencyCache.checkAndRecord(requestId, trackId);
        if (existingTrackId != null) {
            log.info("请求 {} 重复（缓存命中），返回已有 trackId: {}", requestId, existingTrackId);
            return new ReportResult(existingTrackId, LocalDateTime.now().toString(), true);
        }

        // ---- 步骤4: 业务处理（写入 DB） ----
        InspectGenerationRecord record = buildRecord(clientId, requestId, trackId, request);

        try {
            recordRepo.save(record);
            log.info("上报成功: trackId={}, userId={}, type={}, lines={}",
                    trackId, record.getUserId(), record.getInspectType(), record.getCodeLines());
        } catch (DataIntegrityViolationException e) {
            // DB 层唯一约束兜底：request_id 重复
            String msg = e.getMostSpecificCause().getMessage();
            if (msg != null && msg.contains("uk_request_id")) {
                log.info("请求 {} DB幂等兜底触发", requestId);
                // 从 DB 查询已有的 trackId
                InspectGenerationRecord existing = recordRepo.findByRequestId(requestId).orElse(null);
                if (existing != null) {
                    return new ReportResult(existing.getTrackId(),
                            existing.getRecordedAt().toString(), true);
                }
            }
            throw e;
        }

        return new ReportResult(trackId, record.getRecordedAt().toString(), false);
    }

    /**
     * 批量上报。
     *
     * @return 批量结果（total, success, failed, failures）
     */
    @Transactional
    public BatchReportResult batchReport(String clientId, String requestId, BatchReportRequest batchRequest) {
        int total = batchRequest.getReports().size();
        int success = 0;
        List<FailureItem> failures = new ArrayList<>();

        for (int i = 0; i < total; i++) {
            ReportRequest req = batchRequest.getReports().get(i);
            // 每个子请求使用独立的幂等键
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

    /**
     * 构建实体记录。
     */
    private InspectGenerationRecord buildRecord(String clientId, String requestId,
                                                 String trackId, ReportRequest req) {
        ReportRequest.ReporterInfo reporter = req.getReporter();
        ReportRequest.InspectItemInfo item = req.getInspectItem();
        ReportRequest.GenerationInfo gen = req.getGeneration();

        // 解析 ISO 8601 时间
        LocalDateTime generatedAt = parseIso8601(gen.getGeneratedAt());

        // 如果 category 未传或为空，从字典获取
        String category = item.getCategory();
        if (category == null || category.isBlank()) {
            category = typeDictCache.getCategory(item.getType());
        }

        return InspectGenerationRecord.builder()
                .trackId(trackId)
                .inspectId(item.getInspectId())
                .requestId(requestId)
                .userId(reporter.getUserId())
                .userName(reporter.getUserName())
                .team(reporter.getTeam())
                .department(reporter.getDepartment())
                .pdu(reporter.getPdu())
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
                .recordedAt(LocalDateTime.now())
                .build();
    }

    /**
     * 解析 ISO 8601 时间字符串。
     */
    private LocalDateTime parseIso8601(String isoStr) {
        if (isoStr == null || isoStr.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return ZonedDateTime.parse(isoStr, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toLocalDateTime();
        } catch (Exception e) {
            // 尝试不带时区
            return LocalDateTime.parse(isoStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        }
    }

    /**
     * Map 转 JSON 字符串（简化版，生产环境建议用 Jackson）。
     */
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

    // ---- 内部结果类型 ----

    public record ReportResult(String trackId, String recordedAt, boolean isDuplicate) {}

    public record BatchReportResult(int total, int success, int failed, List<FailureItem> failures) {}

    public record FailureItem(String inspectId, String reason) {}
}
