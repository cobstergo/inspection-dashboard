package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Detail query request params.
 *
 * <p>Encapsulates all filter conditions and pagination, maps to GET /api/v1/stats/detail.
 * Replaces the original 8 scattered parameters.</p>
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
