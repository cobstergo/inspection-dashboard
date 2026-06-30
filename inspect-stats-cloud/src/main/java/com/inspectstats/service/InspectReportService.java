package com.inspectstats.service;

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
 * Inspection report service, handles report requests from on-prem agents.
 *
 * <p>Request processing flow:</p>
 * <ol>
 *   <li>Business logic -> write to records table</li>
 *   <li>DB-level unique constraint provides idempotency fallback</li>
 * </ol>
 */
@Service
public class InspectReportService {

    private static final Logger log = LoggerFactory.getLogger(InspectReportService.class);

    private final InspectGenerationRecordMapper recordMapper;

    public InspectReportService(InspectGenerationRecordMapper recordMapper) {
        this.recordMapper = recordMapper;
    }

    /**
     * Handle single inspection report.
     *
     * @param clientId  client identifier
     * @param requestId request ID (for idempotency)
     * @param request   report request body
     * @return report result (trackId + duplicate flag)
     */
    @Transactional
    public ReportResult report(String clientId, String requestId, ReportRequest request) {
        String trackId = generateTrackId();

        InspectGenerationRecord record = buildRecord(clientId, requestId, trackId, request);
        record.setRecordedAt(LocalDateTime.now());
        if (record.getCodeLines() == null) record.setCodeLines(0);

        try {
            recordMapper.insert(record);
            log.info("Report success: trackId={}, userId={}, type={}, lines={}",
                    trackId, record.getUserId(), record.getInspectType(), record.getCodeLines());
        } catch (DuplicateKeyException e) {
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

        return new ReportResult(trackId,
                record.getRecordedAt() != null ? record.getRecordedAt().toString() : "", false);
    }

    /**
     * Handle batch inspection report.
     *
     * @param clientId     client identifier
     * @param requestId    request ID
     * @param batchRequest batch report request body
     * @return batch result (total / success / failed details)
     */
    @Transactional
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
                log.warn("Batch item {} failed: {}", i, e.getMessage());
                failures.add(new FailureItem(
                        req.getInspectItem().getInspectId(),
                        e.getCode() + ": " + e.getMessage()
                ));
            } catch (Exception e) {
                log.error("Batch item {} unexpected error", i, e);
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
            log.debug("ISO offset parse failed, trying local datetime: {}", isoStr);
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
            sb.append(""").append(escapeJson(entry.getKey())).append("":");
            Object v = entry.getValue();
            if (v instanceof String) {
                sb.append(""").append(escapeJson((String) v)).append(""");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append(""").append(escapeJson(String.valueOf(v))).append(""");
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
