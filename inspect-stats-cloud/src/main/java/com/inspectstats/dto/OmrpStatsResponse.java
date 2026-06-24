package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * OMRP instance stats response, maps to GET /api/v1/stats/by-omrp.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OmrpStatsResponse {

    @JsonProperty("omrp_stats")
    private List<OmrpStatItem> omrpStats;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OmrpStatItem {
        @JsonProperty("omrp_address")
        private String omrpAddress;

        @JsonProperty("generation_count")
        private long generationCount;

        @JsonProperty("total_code_lines")
        private long totalCodeLines;

        @JsonProperty("avg_code_lines")
        private double avgCodeLines;

        @JsonProperty("active_users")
        private long activeUsers;

        @JsonProperty("favorite_type")
        private String favoriteType;

        @JsonProperty("last_generated_at")
        private String lastGeneratedAt;
    }
}
