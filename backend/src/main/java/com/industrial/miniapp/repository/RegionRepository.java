package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.RegionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RegionRepository extends JpaRepository<RegionEntity, Long> {
    List<RegionEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(String name, String code);
}
