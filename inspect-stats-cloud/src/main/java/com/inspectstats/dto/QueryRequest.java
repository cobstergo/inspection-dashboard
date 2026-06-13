package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SQL 查询请求。
 */
@Data
public class QueryRequest {

    @NotBlank(message = "sql 不能为空")
    @Size(max = 10000, message = "SQL 长度不能超过10000字符")
    private String sql;

    @JsonProperty("max_rows")
    private int maxRows = 1000;
}
