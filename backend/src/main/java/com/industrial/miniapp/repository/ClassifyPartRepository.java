package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.ClassifyPartEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassifyPartRepository extends JpaRepository<ClassifyPartEntity, Long> {

    List<ClassifyPartEntity> findByParentId(Long parentId);
}
