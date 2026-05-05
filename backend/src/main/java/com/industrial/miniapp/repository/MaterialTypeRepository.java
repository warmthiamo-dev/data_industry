package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.MaterialTypeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaterialTypeRepository extends JpaRepository<MaterialTypeEntity, Long> {
    List<MaterialTypeEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(String name, String code);
}
