package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.MaintenanceRecordEntity;
import com.industrial.miniapp.repository.MaintenanceRecordRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MaintenanceRecordService {

    private final MaintenanceRecordRepository maintenanceRepository;

    private static final AtomicLong idCounter = new AtomicLong(1);

    public MaintenanceRecordService(MaintenanceRecordRepository maintenanceRepository) {
        this.maintenanceRepository = maintenanceRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = maintenanceRepository.findMaxMaintenanceId();
        if (maxId != null && maxId > 0) {
            idCounter.set(maxId + 1);
            log.info("维保编号计数器初始化: 下一个编号={}", maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<MaintenanceRecordEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = maintenanceRepository.findByMaintenanceTypeContainingIgnoreCase(keyword);
        } else {
            entities = maintenanceRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        MaintenanceRecordEntity entity = new MaintenanceRecordEntity();
        Object idVal = data.get("maintenanceId");
        if (idVal == null || String.valueOf(idVal).isBlank() || "null".equals(String.valueOf(idVal))) {
            entity.setMaintenanceId(idCounter.getAndIncrement());
        } else {
            entity.setMaintenanceId(toLong(idVal));
        }
        applyData(entity, data);
        entity = maintenanceRepository.save(entity);
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        MaintenanceRecordEntity entity = maintenanceRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("维保记录不存在: id=" + id));
        applyData(entity, data);
        entity = maintenanceRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        maintenanceRepository.deleteById(Long.parseLong(id));
    }

    private void applyData(MaintenanceRecordEntity entity, Map<String, Object> data) {
        if (data.containsKey("maintenanceType")) entity.setMaintenanceType(str(data.get("maintenanceType")));
        if (data.containsKey("maintenanceDate")) entity.setMaintenanceDate(str(data.get("maintenanceDate")));
        if (data.containsKey("nextMaintenanceDate")) entity.setNextMaintenanceDate(str(data.get("nextMaintenanceDate")));
        if (data.containsKey("technician")) entity.setTechnician(str(data.get("technician")));
        if (data.containsKey("cost")) entity.setCost(str(data.get("cost")));
        if (data.containsKey("costUnit")) entity.setCostUnit(str(data.get("costUnit")));
        if (data.containsKey("costUnitName")) entity.setCostUnitName(str(data.get("costUnitName")));
        if (data.containsKey("status")) entity.setStatus(str(data.get("status")));
        if (data.containsKey("equipmentId")) entity.setEquipmentId(toLong(data.get("equipmentId")));
    }

    private Map<String, Object> toMap(MaintenanceRecordEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("maintenanceId", e.getMaintenanceId());
        m.put("maintenanceType", e.getMaintenanceType());
        m.put("maintenanceDate", e.getMaintenanceDate());
        m.put("nextMaintenanceDate", e.getNextMaintenanceDate());
        m.put("technician", e.getTechnician());
        m.put("cost", e.getCost());
        m.put("costUnit", e.getCostUnit() != null ? e.getCostUnit() : "");
        m.put("costUnitName", e.getCostUnitName() != null ? e.getCostUnitName() : "");
        m.put("status", e.getStatus());
        m.put("equipmentId", e.getEquipmentId() != null ? e.getEquipmentId() : "");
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
