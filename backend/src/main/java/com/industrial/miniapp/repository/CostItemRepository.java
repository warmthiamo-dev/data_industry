package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.CostItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CostItemRepository extends JpaRepository<CostItemEntity, Long> {
    Optional<CostItemEntity> findByPartId(Long partId);
    List<CostItemEntity> findAllByPartIdIn(List<Long> partIds);
    void deleteByPartId(Long partId);
}
