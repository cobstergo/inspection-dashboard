package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 按用户统计响应，对应 GET /api/v1/stats/by-user。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserStatsResponse {

    private List<UserRankItem> ranking;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserRankItem {
        private int rank;

        @JsonProperty("user_id")
        private String userId;

        @JsonProperty("user_name")
        private String userName;

        private String team;

        private long count;

        @JsonProperty("last_generated_at")
        private String lastGeneratedAt;

        @JsonProperty("favorite_type")
        private String favoriteType;
    }
}
