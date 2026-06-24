package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Inspection generation record entity, maps to {@code inspect_generation_records} table.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectGenerationRecord {

    private Long id;
    private String trackId;
    private String inspectId;
    private String requestId;
    private String userId;
    private String userName;
    private String team;
    private String department;
    private String pdu;
    private String inspectType;
    private String inspectTarget;
    private String targetFriendlyName;
    private String category;
    private String omrpAddress;
    private String responsibilityArea;
    private String parameters;
    private String templateName;
    private String templateVersion;
    private String cliVersion;
    private String clientId;
    private String sourceIp;
    private String hostname;
    private Integer codeLines;
    private LocalDateTime generatedAt;
    private LocalDateTime recordedAt;
}
