package com.inspectstats.service;

import com.inspectstats.common.DateRanges;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.mapper.InspectIngestMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 上报数据入库服务。
 *
 * <p>把端上上报的巡检结果按 {@code docs/巡检统计数据库设计.md} 的模型落库，
 * 使运营看板能展示真实上报数据：</p>
 * <ol>
 *   <li>{@code employee} —— 确保提交人存在（报文只有 user_id，故以 user_id 占位姓名）</li>
 *   <li>{@code insp_item} —— UPSERT 巡检项主记录；首次出现记为「新增」，否则「更新」</li>
 *   <li>{@code insp_item_version} —— UPSERT 版本记录</li>
 *   <li>{@code insp_submit_record} —— 追加一条提交记录，供「最新更新」「每日更新」「季度统计」聚合</li>
 * </ol>
 *
 * <p>报文未携带的字段（模块、产品类型、产品型号、现网耗时、是否推送）留空，
 * 看板侧会归入「未分类」。</p>
 */
@Service
public class InspectIngestService {

    private static final Logger log = LoggerFactory.getLogger(InspectIngestService.class);

    /** 报文缺模板版本时写入的占位版本号，保证 NOT NULL 列有值 */
    private static final String UNKNOWN_VERSION = "unknown";

    /** track_id 前缀，保持与 V1 回执一致的风格 */
    private static final String TRACK_PREFIX = "trk-";

    /** track_id 最大长度 */
    private static final int TRACK_MAX_LEN = 64;

    private final InspectIngestMapper ingestMapper;

    public InspectIngestService(InspectIngestMapper ingestMapper) {
        this.ingestMapper = ingestMapper;
    }

    /**
     * 受理单条上报并入库。
     *
     * <p>幂等：同一 {@code requestId} 重复上报时不再写入，直接返回首次的标识并置
     * {@code isDuplicate=true}。判重依据是 {@code insp_submit_record.remark}。</p>
     *
     * @param clientId  客户端标识，仅用于日志
     * @param requestId 上报请求 ID，用于幂等判重
     * @param request   上报报文
     * @return 入库结果（回执标识、记录时间、是否重复）
     */
    @Transactional
    public IngestResult ingest(String clientId, String requestId, ReportRequest request) {
        if (ingestMapper.countSubmitByRequestId(requestId) > 0) {
            log.info("Duplicate report ignored: client={}, requestId={}", clientId, requestId);
            return new IngestResult(trackIdOf(requestId), DateRanges.formatTimestamp(LocalDateTime.now()), true);
        }

        ReportRequest.ReporterInfo reporter = request.getReporter();
        ReportRequest.InspectItemInfo item = request.getInspectItem();
        ReportRequest.GenerationInfo generation = request.getGeneration();

        String itemId = item.getInspectId();
        String empNo = reporter.getUserId();
        String now = DateRanges.formatTimestamp(LocalDateTime.now());
        String submitTime = DateRanges.formatTimestamp(DateRanges.parseIso8601(generation.getGeneratedAt()));
        String versionCode = firstNonBlank(generation.getTemplateVersion(), UNKNOWN_VERSION);
        String itemNameCn = firstNonBlank(item.getTargetFriendlyName(), item.getTarget());
        int codeLines = generation.getCodeLines() == null ? 0 : generation.getCodeLines();

        // 必须在 UPSERT 之前判断，UPSERT 之后无法区分本次是否为首次出现
        boolean existed = ingestMapper.countItem(itemId) > 0;
        String submitType = existed ? "更新" : "新增";

        ingestMapper.upsertEmployee(empNo, empNo, now);
        ingestMapper.upsertItem(itemId, itemNameCn, item.getCategory(),
                generation.getTemplateVersion(), item.getOmrpAddress(), codeLines, now);
        ingestMapper.upsertVersion(itemId, versionCode, codeLines, now);
        ingestMapper.insertSubmitRecord(itemId, empNo, generation.getTemplateVersion(),
                submitType, submitTime, requestId);

        log.info("Report ingested: client={}, requestId={}, itemId={}, empNo={}, type={}, lines={}",
                clientId, requestId, itemId, empNo, submitType, codeLines);

        return new IngestResult(trackIdOf(requestId), now, false);
    }

    /**
     * 受理批量上报：逐条独立处理，单条失败不影响其余条目。
     *
     * @param clientId     客户端标识，仅用于日志
     * @param requestId    批次请求 ID；每条的子请求 ID 为 {@code requestId-i}
     * @param batchRequest 批量报文
     * @return 总条数、成功数、失败数与失败明细
     */
    @Transactional
    public BatchResult ingestBatch(String clientId, String requestId, BatchReportRequest batchRequest) {
        List<ReportRequest> reports = batchRequest.getReports();
        int total = reports.size();
        int success = 0;
        List<Map<String, Object>> failures = new ArrayList<>();

        for (int i = 0; i < total; i++) {
            ReportRequest single = reports.get(i);
            try {
                ingest(clientId, requestId + "-" + i, single);
                success++;
            } catch (Exception e) {
                log.error("Batch item {} failed: itemId={}", i,
                        single.getInspectItem() == null ? null : single.getInspectItem().getInspectId(), e);
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("inspect_id", single.getInspectItem() == null ? null : single.getInspectItem().getInspectId());
                failure.put("reason", e.getMessage());
                failures.add(failure);
            }
        }

        return new BatchResult(total, success, failures.size(), failures);
    }

    /**
     * 由上报请求 ID 推导回执标识。
     *
     * <p>采用确定性推导而非随机值：重复上报时无需额外存储即可返回与首次一致的
     * {@code track_id}，保持与 V1 回执相同的语义。</p>
     *
     * @param requestId 上报请求 ID
     * @return 形如 {@code trk-<requestId>} 的标识，超长时截断
     */
    private String trackIdOf(String requestId) {
        String trackId = TRACK_PREFIX + requestId;
        return trackId.length() <= TRACK_MAX_LEN ? trackId : trackId.substring(0, TRACK_MAX_LEN);
    }

    /**
     * 返回第一个非空白字符串。
     *
     * @param candidates 候选值，按优先级排列
     * @return 首个非空白值；全部为空时返回 null
     */
    private String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }

    /** 单条上报的入库结果 */
    public record IngestResult(String trackId, String recordedAt, boolean isDuplicate) {
    }

    /** 批量上报的入库结果 */
    public record BatchResult(int total, int success, int failed, List<Map<String, Object>> failures) {
    }
}
