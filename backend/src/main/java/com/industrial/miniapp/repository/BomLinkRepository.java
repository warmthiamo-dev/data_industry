package com.industrial.miniapp.repository;

import com.industrial.miniapp.entity.BomLinkEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BomLinkRepository extends JpaRepository<BomLinkEntity, Long> {

    List<BomLinkEntity> findByParentPartIdOrChildPartId(Long parentPartId, Long childPartId);

    void deleteByParentPartIdOrChildPartId(Long parentPartId, Long childPartId);
}
