package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.QualityInspectionEntity;
import com.industrial.miniapp.repository.QualityInspectionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class QualityInspectionService {

    private final QualityInspectionRepository inspectionRepository;

    private static final AtomicLong idCounter = new AtomicLong(1);

    public QualityInspectionService(QualityInspectionRepository inspectionRepository) {
        this.inspectionRepository = inspectionRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = inspectionRepository.findMaxInspectionId();
        if (maxId != null && maxId > 0) {
            idCounter.set(maxId + 1);
            log.info("检测编号计数器初始化: 下一个编号={}", maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<QualityInspectionEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = inspectionRepository.findByInspectionNameContainingIgnoreCase(keyword);
        } else {
            entities = inspectionRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        QualityInspectionEntity entity = new QualityInspectionEntity();
        Object idVal = data.get("inspectionId");
        if (idVal == null || String.valueOf(idVal).isBlank() || "null".equals(String.valueOf(idVal))) {
            entity.setInspectionId(idCounter.getAndIncrement());
        } else {
            entity.setInspectionId(toLong(idVal));
        }
        applyData(entity, data);
        entity = inspectionRepository.save(entity);
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        QualityInspectionEntity entity = inspectionRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("检测记录不存在: id=" + id));
        applyData(entity, data);
        entity = inspectionRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        inspectionRepository.deleteById(Long.parseLong(id));
    }

    private void applyData(QualityInspectionEntity entity, Map<String, Object> data) {
        if (data.containsKey("inspectionName")) entity.setInspectionName(str(data.get("inspectionName")));
        if (data.containsKey("inspector")) entity.setInspector(str(data.get("inspector")));
        if (data.containsKey("inspectionDate")) entity.setInspectionDate(str(data.get("inspectionDate")));
        if (data.containsKey("result")) entity.setResult(str(data.get("result")));
        if (data.containsKey("defectType")) entity.setDefectType(str(data.get("defectType")));
        if (data.containsKey("remark")) entity.setRemark(str(data.get("remark")));
        if (data.containsKey("partId")) entity.setPartId(toLong(data.get("partId")));
        if (data.containsKey("procedureId")) entity.setProcedureId(toLong(data.get("procedureId")));
    }

    private Map<String, Object> toMap(QualityInspectionEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("inspectionId", e.getInspectionId());
        m.put("inspectionName", e.getInspectionName());
        m.put("inspector", e.getInspector());
        m.put("inspectionDate", e.getInspectionDate());
        m.put("result", e.getResult());
        m.put("defectType", e.getDefectType());
        m.put("remark", e.getRemark() != null ? e.getRemark() : "");
        m.put("partId", e.getPartId() != null ? e.getPartId() : "");
        m.put("procedureId", e.getProcedureId() != null ? e.getProcedureId() : "");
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
