package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 巡检类型字典实体，对应 {@code inspect_types} 表。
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
