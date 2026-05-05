package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.CurrencyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CurrencyRepository extends JpaRepository<CurrencyEntity, Long> {
    List<CurrencyEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(String name, String code);
}
