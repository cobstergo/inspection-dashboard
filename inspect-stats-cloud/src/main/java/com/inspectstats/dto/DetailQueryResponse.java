package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Detail query single record.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DetailQueryResponse {

    @JsonProperty("track_id")
    private String trackId;

    @JsonProperty("inspect_id")
    private String inspectId;

    @JsonProperty("user_id")
    private String userId;

    @JsonProperty("user_name")
    private String userName;

    private String team;

    private String department;

    private String pdu;

    @JsonProperty("inspect_type")
    private String inspectType;

    @JsonProperty("inspect_target")
    private String inspectTarget;

    private String category;

    @JsonProperty("omrp_address")
    private String omrpAddress;

    @JsonProperty("responsibility_area")
    private String responsibilityArea;

    @JsonProperty("code_lines")
    private int codeLines;

    @JsonProperty("generated_at")
    private String generatedAt;

    @JsonProperty("source_ip")
    private String sourceIp;

    private String hostname;
}
