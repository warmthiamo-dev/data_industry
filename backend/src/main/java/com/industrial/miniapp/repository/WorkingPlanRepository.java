package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.WorkingPlanEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WorkingPlanRepository extends JpaRepository<WorkingPlanEntity, Long> {

    List<WorkingPlanEntity> findByWorkingPlanNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.workingPlanId), 0) FROM WorkingPlanEntity e")
    Long findMaxWorkingPlanId();
}
