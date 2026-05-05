package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.PlanProcedureEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlanProcedureRepository extends JpaRepository<PlanProcedureEntity, Long> {

    List<PlanProcedureEntity> findByPlanId(Long planId);

    void deleteByPlanId(Long planId);
}
