package com.inspectstats.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Builder;
import lombok.Data;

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

    /** 实际返回的行数，等于 {@code rows.size()}，是截断后的行数而非数据库命中的总行数 */
    @JsonProperty("row_count")
    private int rowCount;

    /** SQL 执行耗时（毫秒），只统计查询本身，不含安全校验与结果组装 */
    @JsonProperty("execution_time_ms")
    private long executionTimeMs;
}
