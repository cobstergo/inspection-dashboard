package com.inspectstats.mapper;

import com.inspectstats.entity.InspectType;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * Inspection type dictionary Mapper (MyBatis).
 */
@Mapper
public interface InspectTypeMapper {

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

    @Select("SELECT * FROM inspect_types WHERE is_active = 1")
    List<InspectType> findActive();

    @Select("SELECT * FROM inspect_types WHERE type_code = #{typeCode}")
    InspectType findByTypeCode(String typeCode);
}
