package com.inspectstats.repository;

import com.inspectstats.entity.InspectType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 巡检类型字典 Repository。
 */
@Repository
public interface InspectTypeRepository extends JpaRepository<InspectType, Long> {

    List<InspectType> findByIsActiveTrue();

    java.util.Optional<InspectType> findByTypeCode(String typeCode);
}
