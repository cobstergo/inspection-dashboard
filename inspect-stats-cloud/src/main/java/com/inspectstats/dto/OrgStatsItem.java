package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Generic org stats item (department/PDU/team/responsibility area).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrgStatsItem {

    /** Identifier (e.g. department name, PDU name) */
    private String name;

    /** Or team / user_id etc. */
    @JsonProperty("generation_count")
    private long generationCount;

    @JsonProperty("total_code_lines")
    private long totalCodeLines;

    @JsonProperty("avg_code_lines")
    private double avgCodeLines;

    @JsonProperty("active_users")
    private long activeUsers;

    @JsonProperty("last_generated_at")
    private String lastGeneratedAt;
}
