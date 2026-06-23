package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 明细查询请求参数。
 *
 * <p>封装所有过滤条件和分页参数，对应 GET /api/v1/stats/detail。
 * 替代原来分散的 8 个独立入参。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DetailQueryRequest {

    @JsonProperty("user_id")
    private String userId;

    private String type;

    private String category;

    private String team;

    @JsonProperty("start_date")
    private String startDate;

    @JsonProperty("end_date")
    private String endDate;

    @Builder.Default
    private int page = 1;

    @JsonProperty("page_size")
    @Builder.Default
    private int pageSize = 20;
}
