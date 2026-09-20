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

    /** 自增主键，由数据库生成 */
    private Long id;

    /** 类型编码，唯一约束列，上报报文里的 {@code type} 取该值 */
    private String typeCode;

    /** 展示名称（中文），用于前端下拉与报表 */
    private String displayName;

    /** 所属分类（大类），如 infrastructure / application / database */
    private String category;

    /** 描述说明，可为 null */
    private String description;

    /** 是否启用；停用后不建议再受理新上报，但历史数据仍可查询 */
    private Boolean isActive;

    /** 展示排序序号，数值小的排前面；仅用于展示，SQL 默认不排序 */
    private Integer sortOrder;

    /** 记录创建时间 */
    private LocalDateTime createdAt;

    /** 记录更新时间 */
    private LocalDateTime updatedAt;
}
