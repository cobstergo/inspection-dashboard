package com.inspectstats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * Batch report request body, maps to POST /api/v1/inspect/report/batch.
 */
@Data
public class BatchReportRequest {

    /**
     * 批量上报条目列表，至少一条；每个元素的结构与单条上报报文完全一致。
     *
     * <p>服务端逐条独立处理，单条失败不影响其余条目，最终返回部分成功的结果。</p>
     */
    @Valid
    @NotEmpty(message = "reports must not be empty")
    private List<ReportRequest> reports;
}
