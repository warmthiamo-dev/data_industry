package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.EquipmentEntity;
import com.industrial.miniapp.repository.EquipmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;

    private static final AtomicLong equipmentIdCounter = new AtomicLong(1);

    public EquipmentService(EquipmentRepository equipmentRepository) {
        this.equipmentRepository = equipmentRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = equipmentRepository.findMaxEquipmentId();
        if (maxId != null && maxId > 0) {
            equipmentIdCounter.set(maxId + 1);
            log.info("设备编码计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<EquipmentEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = equipmentRepository.findByEquipmentNameContainingIgnoreCase(keyword);
        } else {
            entities = equipmentRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        EquipmentEntity entity = new EquipmentEntity();
        Object eqId = data.get("equipmentId");
        if (eqId == null || String.valueOf(eqId).isBlank() || "null".equals(String.valueOf(eqId))) {
            entity.setEquipmentId(equipmentIdCounter.getAndIncrement());
        } else {
            entity.setEquipmentId(toLong(eqId));
        }
        applyData(entity, data);
        entity = equipmentRepository.save(entity);
        log.info("设备创建成功: id={}, equipmentId={}", entity.getId(), entity.getEquipmentId());
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        EquipmentEntity entity = equipmentRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("设备不存在: id=" + id));
        applyData(entity, data);
        entity = equipmentRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        equipmentRepository.deleteById(Long.parseLong(id));
    }

    private void applyData(EquipmentEntity entity, Map<String, Object> data) {
        if (data.containsKey("equipmentname")) entity.setEquipmentName(str(data.get("equipmentname")));
        if (data.containsKey("manufacturer")) entity.setManufacturer(str(data.get("manufacturer")));
        if (data.containsKey("brand")) entity.setBrand(str(data.get("brand")));
        if (data.containsKey("spec_model")) entity.setSpecModel(str(data.get("spec_model")));
        if (data.containsKey("supplier")) entity.setSupplier(str(data.get("supplier")));
        if (data.containsKey("production_date")) entity.setProductionDate(str(data.get("production_date")));
        if (data.containsKey("servicelife")) entity.setServiceLife(toLong(data.get("servicelife")));
        if (data.containsKey("depreciationmethod")) entity.setDepreciationMethod(str(data.get("depreciationmethod")));
        if (data.containsKey("Location")) entity.setLocation(str(data.get("Location")));
        if (data.containsKey("techParams")) entity.setTechParams(str(data.get("techParams")));
        if (data.containsKey("spareParts")) entity.setSpareParts(str(data.get("spareParts")));
    }

    private Map<String, Object> toMap(EquipmentEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("equipmentId", e.getEquipmentId());
        m.put("equipmentname", e.getEquipmentName());
        m.put("manufacturer", e.getManufacturer());
        m.put("brand", e.getBrand());
        m.put("spec_model", e.getSpecModel());
        m.put("supplier", e.getSupplier());
        m.put("production_date", e.getProductionDate());
        m.put("servicelife", e.getServiceLife());
        m.put("depreciationmethod", e.getDepreciationMethod());
        m.put("Location", e.getLocation());
        m.put("techParams", e.getTechParams() != null ? e.getTechParams() : "");
        m.put("spareParts", e.getSpareParts() != null ? e.getSpareParts() : "");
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
