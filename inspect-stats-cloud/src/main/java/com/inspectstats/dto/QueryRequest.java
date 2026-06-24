package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SQL query request.
 */
@Data
public class QueryRequest {

    @NotBlank(message = "sql must not be blank")
    @Size(max = 10000, message = "SQL length must not exceed 10,000 characters")
    private String sql;

    @JsonProperty("max_rows")
    private int maxRows = 1000;
}
