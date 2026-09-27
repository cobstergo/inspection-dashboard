package com.inspectstats.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * SQL query request.
 */
@Data
public class QueryRequest {

    /**
     * 待执行的 SQL 语句，必填，长度不超过 10000 字符。
     *
     * <p>这里只做非空与长度校验；能否执行由服务端的安全校验决定（必须以 SELECT 或 WITH 开头、
     * 禁止多语句与注释）。</p>
     */
    @NotBlank(message = "sql must not be blank")
    @Size(max = 10000, message = "SQL length must not exceed 10,000 characters")
    private String sql;

    /**
     * 返回行数上限，默认 1000。
     *
     * <p>由 JDBC 的 {@code setMaxRows} 在驱动层截断，不需要 SQL 自带 LIMIT。</p>
     */
    @JsonProperty("max_rows")
    private int maxRows = 1000;
}
