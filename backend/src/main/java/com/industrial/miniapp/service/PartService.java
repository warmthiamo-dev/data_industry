package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.PartEntity;
import com.industrial.miniapp.repository.PartRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PartService {

    private final PartRepository partRepository;
    private final BomLinkService bomLinkService;

    private static final AtomicLong materialIdCounter = new AtomicLong(1);

    public PartService(PartRepository partRepository, BomLinkService bomLinkService) {
        this.partRepository = partRepository;
        this.bomLinkService = bomLinkService;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = partRepository.findMaxMaterialId();
        if (maxId != null && maxId > 0) {
            materialIdCounter.set(maxId + 1);
            log.info("物料编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<PartEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = partRepository.findByMaterialNameContainingIgnoreCase(keyword);
        } else {
            entities = partRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        PartEntity entity = new PartEntity();
        Object matId = data.get("MaterialId");
        if (matId == null || String.valueOf(matId).isBlank() || "null".equals(String.valueOf(matId))) {
            entity.setMaterialId(materialIdCounter.getAndIncrement());
        } else {
            entity.setMaterialId(toLong(matId));
        }
        applyData(entity, data);
        entity = partRepository.save(entity);
        log.info("物料创建成功: id={}, materialId={}", entity.getId(), entity.getMaterialId());
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        PartEntity entity = partRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("物料不存在: id=" + id));
        applyData(entity, data);
        entity = partRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        Long partId = Long.parseLong(id);
        // 级联删除关联的 BOM 记录
        try {
            bomLinkService.deleteByPartId(id);
        } catch (Exception e) {
            log.warn("BOM 级联删除失败（继续删除物料）: {}", e.getMessage());
        }
        partRepository.deleteById(partId);
        log.info("物料已删除: id={}", id);
    }

    private void applyData(PartEntity entity, Map<String, Object> data) {
        if (data.containsKey("MaterialName")) entity.setMaterialName(str(data.get("MaterialName")));
        if (data.containsKey("specModel")) entity.setSpecModel(str(data.get("specModel")));
        if (data.containsKey("Supplier")) entity.setSupplier(str(data.get("Supplier")));
        if (data.containsKey("stockQuantity")) entity.setStockQuantity(toLong(data.get("stockQuantity")));
        if (data.containsKey("stockQuantity_unit")) entity.setStockQuantityUnit(str(data.get("stockQuantity_unit")));
        if (data.containsKey("category")) entity.setCategory(str(data.get("category")));
        if (data.containsKey("materialTypeId")) entity.setMaterialTypeId(toLong(data.get("materialTypeId")));
        if (data.containsKey("version")) entity.setVersion(str(data.get("version")));
    }

    private Map<String, Object> toMap(PartEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("MaterialId", e.getMaterialId());
        m.put("MaterialName", e.getMaterialName());
        m.put("specModel", e.getSpecModel());
        m.put("Supplier", e.getSupplier());
        m.put("stockQuantity", e.getStockQuantity());
        m.put("stockQuantity_unit", e.getStockQuantityUnit() != null ? e.getStockQuantityUnit() : "件");
        m.put("category", e.getCategory() != null ? e.getCategory() : "");
        m.put("materialTypeId", e.getMaterialTypeId());
        m.put("version", e.getVersion() != null ? e.getVersion() : "1.0");
        m.put("_xdmfId", e.getId());
        m.put("_masterId", e.getId());
        return m;
    }

    private static String str(Object val) {
        return val == null ? null : val.toString();
    }

    private static Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString().trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
