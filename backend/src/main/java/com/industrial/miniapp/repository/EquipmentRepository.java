package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.EquipmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface EquipmentRepository extends JpaRepository<EquipmentEntity, Long> {

    List<EquipmentEntity> findByEquipmentNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.equipmentId), 0) FROM EquipmentEntity e")
    Long findMaxEquipmentId();
}
