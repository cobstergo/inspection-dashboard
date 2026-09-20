package com.inspectstats.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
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

    /**
     * 组织维度占位值。
     *
     * <p>表定义中 {@code department} / {@code pdu} 为 NOT NULL，但当前上报报文
     * （{@link ReportRequest.ReporterInfo}）只携带 {@code user_id}，若落库 null 会触发
     * NOT NULL 约束导致整条上报失败。此处写入占位值以保证上报链路可用。</p>
     */
    private static final String UNKNOWN_ORG = "未知";

    private final InspectGenerationRecordMapper recordMapper;

    /**
     * 构造上报服务。
     *
     * @param recordMapper 生成记录 Mapper，本服务的唯一依赖
     */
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
        } catch (DataAccessException e) {
            // 注意：这里不能只 catch DuplicateKeyException。SQLite 驱动的约束异常
            // SQLState 为 null，Spring 无法归类为 DuplicateKeyException，只会抛出
            // UncategorizedSQLException，导致幂等兜底永远不生效（上报直接 500）。
            // 因此按「最具体原因」的消息判断是否落在 request_id 唯一约束上。
            Throwable root = e.getMostSpecificCause();
            String msg = root != null ? root.getMessage() : e.getMessage();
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

    /**
     * 把上报报文装配成待落库的实体。
     *
     * <p>字段来源：跟踪号与请求号由服务端生成/透传，巡检项与生成信息取自报文；
     * 组织维度中的 {@code userName}、{@code team} 报文未提供，保持 {@code null}；
     * {@code department}、{@code pdu} 因表中为 NOT NULL，统一写 {@link #UNKNOWN_ORG} 占位；
     * 报文的 {@code parameters} 会先序列化为 JSON 字符串再落库（为空则不落库）。</p>
     *
     * @param clientId  客户端标识，取自请求头 {@code X-Client-ID} 或调用方 IP
     * @param requestId 请求 ID，用于幂等去重
     * @param trackId   本次上报的跟踪号
     * @param req       上报报文
     * @return 装配完成的记录实体；{@code recordedAt} 尚未设置，由调用方补齐
     */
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
                .department(UNKNOWN_ORG)
                .pdu(UNKNOWN_ORG)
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

    /**
     * 解析报文中的 {@code generated_at} 时间串。
     *
     * <p>优先按带时区偏移的 ISO-8601（如 {@code 2026-06-09T18:30:00+08:00}）解析，再转换为本地时间；
     * 解析失败则退化为不带时区的本地时间格式。入参为 null 或空白时直接取当前时间兜底。
     * 两种格式都解析不了时仍会抛出 {@code DateTimeParseException}。</p>
     *
     * @param isoStr ISO-8601 时间串，可为 null 或空白
     * @return 对应的本地时间
     */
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

    /**
     * 手工把报文中的 {@code parameters} 序列化成 JSON 对象字符串。
     *
     * <p>不引入 Jackson 是为可选字段省去额外的序列化配置。取值规则：字符串按字符串转义后加引号，
     * 数字与布尔原样输出，其它类型统一转成字符串。转义仅处理反斜杠与双引号，
     * 不处理换行等控制字符，因此只适合内部结构简单的参数表。</p>
     *
     * @param map 参数键值对，可为 null
     * @return JSON 对象字符串；入参为 null 或空 Map 时返回 {@code null}（不落库空串）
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

    /**
     * 转义 JSON 字符串值中的特殊字符。
     *
     * <p>只处理反斜杠与双引号（反斜杠先转义，避免二次转义）。换行、制表符等控制字符不处理，
     * 仅供 {@link #mapToJson} 拼装内部参数表使用。</p>
     *
     * @param s 原始字符串，不可为 null
     * @return 可安全置于 JSON 双引号内的字符串
     */
    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * 生成跟踪号，格式为 {@code trk-yyyyMMdd-<8 位十六进制>}。
     *
     * <p>日期段取服务端本地日期，随机段截取 UUID 的前 8 位。该方法本身不保证全局唯一，
     * 唯一性最终由数据库 {@code track_id} 唯一约束兜底。</p>
     *
     * @return 新的跟踪号
     */
    private String generateTrackId() {
        return "trk-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * 单条上报的处理结果。
     *
     * @param trackId     跟踪号；命中幂等时返回首次上报的跟踪号
     * @param recordedAt  落库时间的字符串形式；命中幂等时为首次落库时间
     * @param isDuplicate 是否为幂等命中，{@code true} 表示本次未新增记录
     */
    public record ReportResult(String trackId, String recordedAt, boolean isDuplicate) {}
    /**
     * 批量上报的处理结果。
     *
     * <p>批量条目逐条独立处理，单条失败不影响其余条目，因此结果可能是部分成功。</p>
     *
     * @param total    提交的条目总数
     * @param success  成功写入的条目数
     * @param failed   失败的条目数，等于 {@code failures.size()}
     * @param failures 失败明细，按提交顺序排列
     */
    public record BatchReportResult(int total, int success, int failed, List<FailureItem> failures) {}
    /**
     * 批量上报中单条失败的原因。
     *
     * @param inspectId 失败条目对应的巡检项 ID，便于地端定位具体是哪一条
     * @param reason    失败原因，格式为 {@code 错误码: 描述}；非业务异常统一以 {@code 5000:} 开头
     */
    public record FailureItem(@JsonProperty("inspect_id") String inspectId, String reason) {}
}
