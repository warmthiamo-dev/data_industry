package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.MaintenanceRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecordEntity, Long> {

    List<MaintenanceRecordEntity> findByMaintenanceTypeContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.maintenanceId), 0) FROM MaintenanceRecordEntity e")
    Long findMaxMaintenanceId();
}
