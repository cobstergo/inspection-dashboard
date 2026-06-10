package com.inspectstats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 批量上报请求体，对应 POST /api/v1/inspect/report/batch。
 */
@Data
public class BatchReportRequest {

    @Valid
    @NotEmpty(message = "reports 不能为空")
    private List<ReportRequest> reports;
}
