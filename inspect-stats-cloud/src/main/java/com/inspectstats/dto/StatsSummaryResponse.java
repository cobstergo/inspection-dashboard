package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Overall stats summary response, maps to GET /api/v1/stats/summary.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatsSummaryResponse {

    private PeriodInfo period;

    @JsonProperty("total_generations")
    private long totalGenerations;

    @JsonProperty("total_code_lines")
    private long totalCodeLines;

    @JsonProperty("avg_code_lines")
    private double avgCodeLines;

    @JsonProperty("active_users")
    private long activeUsers;

    @JsonProperty("active_teams")
    private long activeTeams;

    @JsonProperty("active_departments")
    private long activeDepartments;

    @JsonProperty("active_pdus")
    private long activePdus;

    @JsonProperty("active_clients")
    private long activeClients;

    @JsonProperty("active_omrp_instances")
    private long activeOmrpInstances;

    @JsonProperty("responsibility_areas_count")
    private long responsibilityAreasCount;

    @JsonProperty("inspect_types_count")
    private long inspectTypesCount;

    /** Category coverage: category -> count */
    private Map<String, Long> coverage;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PeriodInfo {
        private String start;
        private String end;
    }
}
