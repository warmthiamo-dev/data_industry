package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.PartEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PartRepository extends JpaRepository<PartEntity, Long> {

    List<PartEntity> findByMaterialNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.materialId), 0) FROM PartEntity e")
    Long findMaxMaterialId();
}
