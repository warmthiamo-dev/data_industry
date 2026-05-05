package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.QualityInspectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface QualityInspectionRepository extends JpaRepository<QualityInspectionEntity, Long> {

    List<QualityInspectionEntity> findByInspectionNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.inspectionId), 0) FROM QualityInspectionEntity e")
    Long findMaxInspectionId();
}
