package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.ProductionOrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrderEntity, Long> {

    List<ProductionOrderEntity> findByOrderNameContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.orderId), 0) FROM ProductionOrderEntity e")
    Long findMaxOrderId();
}
