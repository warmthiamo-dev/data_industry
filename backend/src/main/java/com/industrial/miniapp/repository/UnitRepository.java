package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.UnitEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UnitRepository extends JpaRepository<UnitEntity, Long> {
    List<UnitEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(String name, String code);
}
