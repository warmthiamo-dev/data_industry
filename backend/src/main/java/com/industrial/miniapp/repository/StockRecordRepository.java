package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.StockRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface StockRecordRepository extends JpaRepository<StockRecordEntity, Long> {

    List<StockRecordEntity> findByRecordTypeContainingIgnoreCase(String keyword);

    @Query("SELECT COALESCE(MAX(e.stockRecordId), 0) FROM StockRecordEntity e")
    Long findMaxStockRecordId();
}
