package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 组织统计通用条目（部门/PDU/团队/责任田）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrgStatsItem {

    /** 标识（如 department name, pdu name） */
    private String name;

    /** 或 team / user_id 等 */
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
