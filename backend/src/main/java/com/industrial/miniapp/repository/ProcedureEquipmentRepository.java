package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.ProcedureEquipmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProcedureEquipmentRepository extends JpaRepository<ProcedureEquipmentEntity, Long> {

    List<ProcedureEquipmentEntity> findByProcedureId(Long procedureId);

    void deleteByProcedureId(Long procedureId);
}
