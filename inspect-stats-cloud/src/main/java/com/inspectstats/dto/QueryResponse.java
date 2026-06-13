package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * SQL 查询响应。
 */
@Data
@Builder
public class QueryResponse {

    /** 列名列表（按 SELECT 顺序） */
    private List<String> columns;

    /** 数据行，每行为 column_name -> value 的 Map */
    private List<Map<String, Object>> rows;

    @JsonProperty("row_count")
    private int rowCount;

    @JsonProperty("execution_time_ms")
    private long executionTimeMs;
}
