package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Inspection type stats response, maps to GET /api/v1/stats/by-type.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TypeStatsResponse {

    private List<TypeStatItem> types;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TypeStatItem {
        private String type;

        @JsonProperty("display_name")
        private String displayName;

        private String category;

        private long count;

        @JsonProperty("user_count")
        private long userCount;

        @JsonProperty("avg_per_user")
        private double avgPerUser;
    }
}
