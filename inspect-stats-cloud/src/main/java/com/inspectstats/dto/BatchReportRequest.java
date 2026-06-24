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

    @Valid
    @NotEmpty(message = "reports must not be empty")
    private List<ReportRequest> reports;
}
