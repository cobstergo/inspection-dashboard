package com.inspectstats.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.InspectVocabulary;
import com.inspectstats.common.Logs;
import com.inspectstats.common.Texts;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectIngestMapper;

/**
 * 上报数据入库服务。
 *
 * <p>把端上上报的巡检结果按 {@code docs/巡检统计数据库设计.md} 的模型落库：</p>
 * <ol>
 *   <li><b>{@code insp_submit_record}</b> —— 追加一条提交记录，供「最新更新」「每日更新」
 *       「季度统计」「提交人排行」「运营对比分析」聚合。这是本服务**主要**写入的业务表。</li>
 *   <li><b>巡检项占位与所属部门</b> —— 上报的巡检项不在目录里时，补一条
 *       {@code status='unregistered'} 的占位记录（只写上报带来的信息，绝不覆盖目录已有的字段）；
 *       目录里已有时，只刷新它的**所属部门**。看板的明细列表是从 {@code insp_item} 出发的，
 *       没有这条占位，上报了也看不到。</li>
 *   <li><b>员工资料</b> —— 交给 {@link EmployeeSyncService#syncByEmpNo(String)} 按工号补全
 *       （预留的数据源未接入时是空操作），随后用
 *       {@link EmployeeSyncService#findDepartment(String)} 取回上报人的部门</li>
 * </ol>
 *
 * <p><b>巡检项所属部门的口径</b>：上报人的部门就是该巡检项的所属部门，以**最后一次上报**为准
 * （{@code insp_item.dept_id} / {@code dept_name}）。因此这里先补全员工资料、再写巡检项 ——
 * 顺序反了就取不到部门。</p>
 *
 * <p>因此上报只需「工号 + 巡检项ID + OMRP 链接」这几项关键信息即可完成入库；
 * 报文里其余字段（目标、分类、代码行数等）当前不落库，需要时从巡检项主数据取。</p>
 *
 * <p><b>空值约定</b></p>
 * <p>报文取值一律走 {@link Optional}：「第一段缺失就取第二段」这类回退链交给
 * {@link Texts#firstNonBlank}，缺失的必填段用 {@link BusinessException} 明确拒绝，
 * 而不是等着某处抛出 {@code NullPointerException} 变成 500。</p>
 */
@Service
public class InspectIngestService {
    private static final Logger log = LoggerFactory.getLogger(InspectIngestService.class);

    /** track_id 前缀，保持与 V1 回执一致的风格 */
    private static final String TRACK_PREFIX = "trk-";

    /** track_id 最大长度 */
    private static final int TRACK_MAX_LEN = 64;

    private final InspectIngestMapper ingestMapper;
    private final EmployeeSyncService employeeSyncService;

    /**
     * 构造服务。
     *
     * @param ingestMapper        提交记录与巡检项占位记录的写入 Mapper
     * @param employeeSyncService 按工号补全员工资料的服务；数据源未接入时是空操作
     */
    public InspectIngestService(InspectIngestMapper ingestMapper, EmployeeSyncService employeeSyncService) {
        this.ingestMapper = ingestMapper;
        this.employeeSyncService = employeeSyncService;
    }

    /**
     * 受理单条上报并入库。
     *
     * <p>写 {@code insp_submit_record}，并顺带维护 {@code insp_item} 的占位记录与所属部门。
     * 员工资料由 {@link EmployeeSyncService} 按工号补全，巡检项资料由内置主数据 +
     * 每日刷新任务维护 —— 上报不负责建员工、也不负责建巡检项。</p>
     *
     * <p>幂等：同一 {@code requestId} 重复上报时不再写入，直接返回首次的标识并置
     * {@code isDuplicate=true}。判重依据是 {@code insp_submit_record.remark}。</p>
     *
     * @param clientId  客户端标识，仅用于日志
     * @param requestId 上报请求 ID，用于幂等判重
     * @param request   上报报文
     * @return 入库结果（回执标识、记录时间、是否重复）
     * @throws com.inspectstats.exception.BusinessException 报文缺少 {@code reporter}、
     *         {@code inspect_item} 或 {@code generation} 三段之一时抛出（错误码 1001）；
     *         正常请求已在控制器被 {@code @Valid} 拦下，这里是直接调用服务时的兜底
     */
    @Transactional
    public IngestResult ingest(String clientId, String requestId, ReportRequest request) {
        if (ingestMapper.countSubmitByRequestId(requestId) > 0) {
            log.info("Duplicate report ignored: client={}, requestId={}", clientId, requestId);
            return new IngestResult(trackIdOf(requestId), DateRanges.nowTimestamp(), true);
        }

        // 报文三段都是必填（DTO 上已有 @NotNull + @Valid）；这里再兜一次，
        // 让「服务被直接调用」时也得到可解释的 1001，而不是 NPE 导致的 500
        ReportRequest.ReporterInfo reporter = Optional.ofNullable(request.getReporter())
                .orElseThrow(() -> BusinessException.missingParam("reporter"));
        ReportRequest.InspectItemInfo item = Optional.ofNullable(request.getInspectItem())
                .orElseThrow(() -> BusinessException.missingParam("inspect_item"));
        ReportRequest.GenerationInfo generation = Optional.ofNullable(request.getGeneration())
                .orElseThrow(() -> BusinessException.missingParam("generation"));

        String itemId = item.getInspectId();
        String empNo = reporter.getUserId();
        String omrpLink = item.getOmrpAddress();
        String now = DateRanges.nowTimestamp();
        String submitTime = DateRanges.formatTimestamp(DateRanges.parseIso8601(generation.getGeneratedAt()));
        String versionCode =
                Texts.firstNonBlank(generation.getTemplateVersion()).orElse(InspectVocabulary.VERSION_UNKNOWN);

        // 口径：该巡检项的「首次提交」记为新增。巡检项主数据是内置的，
        // 因此不能再按「巡检项是否存在」判断。
        String submitType = ingestMapper.countSubmitByItem(itemId) > 0
                ? InspectVocabulary.SUBMIT_TYPE_UPDATE
                : InspectVocabulary.SUBMIT_TYPE_NEW;

        // 先补全上报人资料并取回其部门 —— 巡检项的所属部门就是上报人的部门，
        // 顺序反了就取不到，占位记录也只能带着空部门落库
        Optional<EmployeeSyncService.EmployeeDept> reporterDept = reporterDepartment(empNo);

        // 目录里没有这个巡检项时先登记一条占位记录。
        // 否则提交记录虽然落库了，却不会出现在「最新更新的巡检项」等明细列表里
        // —— 那些查询是从 insp_item 出发的。占位只写上报带来的信息，
        // 且目录已有该巡检项时不做任何覆盖。
        if (ingestMapper.countItem(itemId) == 0) {
            // 名称回退链：可读名称 → 巡检目标 → 巡检项ID（总会有一个可用值）
            String placeholderName = Texts.firstNonBlank(item.getTargetFriendlyName(), item.getTarget())
                    .orElse(itemId);
            ingestMapper.insertPlaceholderItem(new InspectIngestMapper.PlaceholderItemParam(
                    itemId,
                    reporterDept.map(EmployeeSyncService.EmployeeDept::deptId).orElse(null),
                    reporterDept.map(EmployeeSyncService.EmployeeDept::deptName).orElse(null),
                    placeholderName,
                    versionCode,
                    omrpLink,
                    InspectVocabulary.ITEM_STATUS_UNREGISTERED,
                    now));
            log.info(
                    "Inspection item not in catalogue, registered a placeholder: itemId={}, name={}",
                    itemId,
                    placeholderName);
        } else {
            // 目录里已有：只刷新所属部门，绝不覆盖主数据里的其它字段。
            // 取不到部门时保持原值 —— 用空值覆盖等于丢数据，而不是「以最后一次上报为准」
            reporterDept.ifPresent(dept -> ingestMapper.updateItemDepartment(
                    new InspectIngestMapper.ItemDepartmentParam(itemId, dept.deptId(), dept.deptName())));
        }

        ingestMapper.insertSubmitRecord(new InspectIngestMapper.SubmitRecordParam(
                itemId, empNo, omrpLink, versionCode, submitType, submitTime, requestId));

        log.info(
                "Report ingested: client={}, requestId={}, itemId={}, empNo={}, omrp={}, type={}",
                clientId,
                requestId,
                itemId,
                empNo,
                // OMRP 链接可能带 user:password@，而日志会长期留存、还会被贴进工单，先脱敏
                Logs.maskUrl(omrpLink),
                submitType);

        return new IngestResult(trackIdOf(requestId), now, false);
    }

    /**
     * 补全上报人资料并取回其部门。
     *
     * <p>整段都吞掉异常：补全员工资料与回查部门都是「顺带做的事」，
     * 任何失败都不应让上报本身失败，最差的结果只是巡检项的所属部门保持原值。</p>
     *
     * @param empNo 上报人工号
     * @return 上报人所在部门；数据源未接入、员工不存在或查询失败时为 {@link Optional#empty()}
     */
    private Optional<EmployeeSyncService.EmployeeDept> reporterDepartment(String empNo) {
        try {
            employeeSyncService.syncByEmpNo(empNo);
            return employeeSyncService.findDepartment(empNo);
        } catch (Exception e) {
            log.warn("Employee profile fill failed, report still accepted: empNo={}", empNo, e);
            return Optional.empty();
        }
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
        // reports 可能整个缺失，按「空批次」处理，避免在 size() 上抛 NPE
        List<ReportRequest> reports =
                Optional.ofNullable(batchRequest.getReports()).orElseGet(List::of);
        int total = reports.size();
        int success = 0;
        List<Map<String, Object>> failures = new ArrayList<>();

        for (int i = 0; i < total; i++) {
            ReportRequest single = reports.get(i);
            // 失败明细里回传巡检项ID；这一层取不到就算了（报文本身就残缺）
            String itemId = Optional.ofNullable(single.getInspectItem())
                    .map(ReportRequest.InspectItemInfo::getInspectId)
                    .orElse(null);
            try {
                ingest(clientId, requestId + "-" + i, single);
                success++;
            } catch (Exception e) {
                log.error("Batch item {} failed: itemId={}", i, itemId, e);
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("inspect_id", itemId);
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
     * 单条上报的入库结果。
     *
     * @param trackId     回执标识，形如 {@code trk-<requestId>}；重复上报时与首次一致
     * @param recordedAt  入库时间（yyyy-MM-dd HH:mm:ss，服务端时钟）
     * @param isDuplicate 是否命中幂等判重（true 表示本次未写入新记录）
     */
    public record IngestResult(String trackId, String recordedAt, boolean isDuplicate) {}

    /**
     * 批量上报的入库结果。
     *
     * <p>失败明细在紧凑构造器里做了一次 {@link List#copyOf} —— 结果对象一旦交回调用方
     * 就不可再被外部改动，避免「调用方改列表、日志里却记录旧内容」这类隐蔽问题。</p>
     *
     * @param total    报文里的总条数
     * @param success  成功入库的条数
     * @param failed   失败条数，等于 {@code failures.size()}
     * @param failures 失败明细，每项含 {@code inspect_id} 与 {@code reason}
     */
    public record BatchResult(int total, int success, int failed, List<Map<String, Object>> failures) {
        /**
         * 显式写出规范构造器（而不是紧凑构造器）并做防御性拷贝：
         * 结果对象一旦交回调用方，其失败明细就不可再被外部改动，
         * 避免「调用方改列表、日志里却记录旧内容」这类隐蔽问题。
         *
         * @param total    报文里的总条数
         * @param success  成功入库的条数
         * @param failed   失败条数
         * @param failures 失败明细；此处会被拷贝为不可变列表
         */
        public BatchResult(int total, int success, int failed, List<Map<String, Object>> failures) {
            this.total = total;
            this.success = success;
            this.failed = failed;
            this.failures = List.copyOf(failures);
        }
    }
}
