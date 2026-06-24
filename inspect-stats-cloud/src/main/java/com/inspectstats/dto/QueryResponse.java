package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * SQL query response.
 */
@Data
@Builder
public class QueryResponse {

    /** Column name list (in SELECT order) */
    private List<String> columns;

    /** Data rows, each is a column_name -> value Map */
    private List<Map<String, Object>> rows;

    @JsonProperty("row_count")
    private int rowCount;

    @JsonProperty("execution_time_ms")
    private long executionTimeMs;
}
