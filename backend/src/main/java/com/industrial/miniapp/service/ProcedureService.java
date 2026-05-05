package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.WorkingProcedureEntity;
import com.industrial.miniapp.entity.ProcedureEquipmentEntity;
import com.industrial.miniapp.repository.WorkingProcedureRepository;
import com.industrial.miniapp.repository.ProcedureEquipmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ProcedureService {

    private final WorkingProcedureRepository procedureRepository;
    private final ProcedureEquipmentRepository procEqRepository;

    private static final AtomicLong processIdCounter = new AtomicLong(1);

    public ProcedureService(WorkingProcedureRepository procedureRepository,
                            ProcedureEquipmentRepository procEqRepository) {
        this.procedureRepository = procedureRepository;
        this.procEqRepository = procEqRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = procedureRepository.findMaxProcessId();
        if (maxId != null && maxId > 0) {
            processIdCounter.set(maxId + 1);
            log.info("工序编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<WorkingProcedureEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = procedureRepository.findByProcessNameContainingIgnoreCase(keyword);
        } else {
            entities = procedureRepository.findAll();
        }

        // 查询所有工序-设备关系，按 procedureId 分组
        Map<Long, List<Long>> eqMap = procEqRepository.findAll().stream()
                .collect(Collectors.groupingBy(
                        ProcedureEquipmentEntity::getProcedureId,
                        Collectors.mapping(ProcedureEquipmentEntity::getEquipmentId, Collectors.toList())
                ));

        return entities.stream().map(proc -> {
            Map<String, Object> m = toMap(proc);
            m.put("equipmentIds", eqMap.getOrDefault(proc.getId(), Collections.emptyList()));
            return m;
        }).collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> data) {
        WorkingProcedureEntity entity = new WorkingProcedureEntity();
        Object procIdVal = data.get("ProcessId");
        if (procIdVal == null || String.valueOf(procIdVal).isBlank() || "null".equals(String.valueOf(procIdVal))) {
            entity.setProcessId(processIdCounter.getAndIncrement());
        } else {
            entity.setProcessId(toLong(procIdVal));
        }
        applyData(entity, data);
        entity = procedureRepository.save(entity);

        // 创建工序-设备关系
        List<?> equipmentIds = (List<?>) data.get("equipmentIds");
        if (equipmentIds != null && !equipmentIds.isEmpty()) {
            createEquipmentRelations(entity.getId(), equipmentIds);
        }

        Map<String, Object> result = toMap(entity);
        result.put("equipmentIds", equipmentIds != null ? equipmentIds : Collections.emptyList());
        return result;
    }

    @Transactional
    public Map<String, Object> update(String id, Map<String, Object> data) {
        Long entityId = Long.parseLong(id);
        WorkingProcedureEntity entity = procedureRepository.findById(entityId)
                .orElseThrow(() -> new RuntimeException("工序不存在: id=" + id));
        applyData(entity, data);
        entity = procedureRepository.save(entity);

        // 重建设备关系
        procEqRepository.deleteByProcedureId(entityId);
        List<?> equipmentIds = (List<?>) data.get("equipmentIds");
        if (equipmentIds != null && !equipmentIds.isEmpty()) {
            createEquipmentRelations(entityId, equipmentIds);
        }

        Map<String, Object> result = toMap(entity);
        result.put("equipmentIds", equipmentIds != null ? equipmentIds : Collections.emptyList());
        return result;
    }

    @Transactional
    public void delete(String id) {
        Long entityId = Long.parseLong(id);
        procEqRepository.deleteByProcedureId(entityId);
        procedureRepository.deleteById(entityId);
    }

    private void createEquipmentRelations(Long procedureId, List<?> equipmentIds) {
        for (Object eqId : equipmentIds) {
            ProcedureEquipmentEntity rel = new ProcedureEquipmentEntity();
            rel.setProcedureId(procedureId);
            rel.setEquipmentId(toLong(eqId));
            procEqRepository.save(rel);
        }
        log.info("已创建 {} 条工序-设备关联关系 (工序={})", equipmentIds.size(), procedureId);
    }

    private void applyData(WorkingProcedureEntity entity, Map<String, Object> data) {
        if (data.containsKey("ProcessName")) entity.setProcessName(str(data.get("ProcessName")));
        if (data.containsKey("processStep")) entity.setProcessStep(str(data.get("processStep")));
        if (data.containsKey("Operator")) entity.setOperator(str(data.get("Operator")));
        if (data.containsKey("StartTime")) entity.setStartTime(str(data.get("StartTime")));
        if (data.containsKey("EndTime")) entity.setEndTime(str(data.get("EndTime")));
        if (data.containsKey("Pro_Teq")) entity.setProTeq(str(data.get("Pro_Teq")));
    }

    private Map<String, Object> toMap(WorkingProcedureEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("ProcessId", e.getProcessId());
        m.put("ProcessName", e.getProcessName());
        m.put("processStep", e.getProcessStep());
        m.put("Operator", e.getOperator());
        m.put("StartTime", e.getStartTime());
        m.put("EndTime", e.getEndTime());
        m.put("Pro_Teq", e.getProTeq());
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
