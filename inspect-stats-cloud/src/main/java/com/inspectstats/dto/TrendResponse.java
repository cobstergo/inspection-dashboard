package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Generation trend response, maps to GET /api/v1/stats/trend.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrendResponse {

    private String granularity;

    private List<TrendPoint> points;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint {
        private String date;
        private long count;

        @JsonProperty("unique_users")
        private long uniqueUsers;
    }
}
