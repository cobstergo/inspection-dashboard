package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Inspection type dictionary entity, maps to {@code inspect_types} table.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectType {

    private Long id;
    private String typeCode;
    private String displayName;
    private String category;
    private String description;
    private Boolean isActive;
    private Integer sortOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
