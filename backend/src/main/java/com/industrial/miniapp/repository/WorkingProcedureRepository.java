package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.WorkingProcedureEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WorkingProcedureRepository extends JpaRepository<WorkingProcedureEntity, Long> {

    List<WorkingProcedureEntity> findByProcessNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.processId), 0) FROM WorkingProcedureEntity e")
    Long findMaxProcessId();
}
