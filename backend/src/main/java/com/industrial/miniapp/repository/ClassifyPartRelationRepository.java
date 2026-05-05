package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.ClassifyPartRelationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassifyPartRelationRepository extends JpaRepository<ClassifyPartRelationEntity, Long> {

    List<ClassifyPartRelationEntity> findByPartId(Long partId);

    List<ClassifyPartRelationEntity> findByCategoryId(Long categoryId);

    void deleteByPartId(Long partId);

    void deleteByCategoryId(Long categoryId);
}
