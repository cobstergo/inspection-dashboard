package com.inspectstats.mapper;

import com.inspectstats.entity.InspectType;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * Inspection type dictionary Mapper (MyBatis).
 */
@Mapper
public interface InspectTypeMapper {

    /**
     * 查询巡检类型字典全量数据，包含已停用项。
     *
     * <p>SQL 未加 ORDER BY，返回顺序由数据库决定；需要稳定顺序时请按 {@code sort_order} 自行排序。</p>
     *
     * @return 全部巡检类型；表中无数据时返回空列表
     */
    @Select("SELECT * FROM inspect_types")
    @Results(id = "inspectTypeResult", value = {
        @Result(property = "typeCode", column = "type_code"),
        @Result(property = "displayName", column = "display_name"),
        @Result(property = "isActive", column = "is_active"),
        @Result(property = "sortOrder", column = "sort_order"),
        @Result(property = "createdAt", column = "created_at"),
        @Result(property = "updatedAt", column = "updated_at")
    })
    List<InspectType> findAll();

    /**
     * 查询启用中的巡检类型（{@code is_active = 1}）。
     *
     * <p>适合用于上报校验或下拉选项；同样未加 ORDER BY。</p>
     *
     * @return 启用状态的巡检类型；无数据时返回空列表
     */
    @Select("SELECT * FROM inspect_types WHERE is_active = 1")
    List<InspectType> findActive();

    /**
     * 按类型编码查询巡检类型，用于校验上报报文里的 {@code type} 是否为已知类型。
     *
     * <p>不过滤启用状态，已停用的类型同样会被返回。</p>
     *
     * @param typeCode 类型编码，对应 {@code inspect_types.type_code}（唯一约束）
     * @return 命中记录；不存在时返回 {@code null}
     */
    @Select("SELECT * FROM inspect_types WHERE type_code = #{typeCode}")
    InspectType findByTypeCode(String typeCode);
}
