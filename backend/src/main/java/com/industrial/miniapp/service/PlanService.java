package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.WorkingPlanEntity;
import com.industrial.miniapp.entity.PlanProcedureEntity;
import com.industrial.miniapp.repository.WorkingPlanRepository;
import com.industrial.miniapp.repository.PlanProcedureRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PlanService {

    private final WorkingPlanRepository planRepository;
    private final PlanProcedureRepository planProcRepository;

    private static final AtomicLong workingPlanIdCounter = new AtomicLong(1);

    public PlanService(WorkingPlanRepository planRepository,
                       PlanProcedureRepository planProcRepository) {
        this.planRepository = planRepository;
        this.planProcRepository = planProcRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = planRepository.findMaxWorkingPlanId();
        if (maxId != null && maxId > 0) {
            workingPlanIdCounter.set(maxId + 1);
            log.info("工艺路线编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<WorkingPlanEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = planRepository.findByWorkingPlanNameContainingIgnoreCase(keyword);
        } else {
            entities = planRepository.findAll();
        }

        // 查询所有路线-工序关系，按 planId 分组
        Map<Long, List<Long>> procMap = planProcRepository.findAll().stream()
                .collect(Collectors.groupingBy(
                        PlanProcedureEntity::getPlanId,
                        Collectors.mapping(PlanProcedureEntity::getProcedureId, Collectors.toList())
                ));

        return entities.stream().map(plan -> {
            Map<String, Object> m = toMap(plan);
            m.put("procedureIds", procMap.getOrDefault(plan.getId(), Collections.emptyList()));
            return m;
        }).collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> data) {
        WorkingPlanEntity entity = new WorkingPlanEntity();
        Object planIdVal = data.get("WorkingPlanId");
        if (planIdVal == null || String.valueOf(planIdVal).isBlank() || "null".equals(String.valueOf(planIdVal))) {
            entity.setWorkingPlanId(workingPlanIdCounter.getAndIncrement());
        } else {
            entity.setWorkingPlanId(toLong(planIdVal));
        }
        applyData(entity, data);
        entity = planRepository.save(entity);

        // 创建工序关联关系
        List<?> procedureIds = (List<?>) data.get("procedureIds");
        if (procedureIds != null && !procedureIds.isEmpty()) {
            createProcedureRelations(entity.getId(), procedureIds);
        }

        Map<String, Object> result = toMap(entity);
        result.put("procedureIds", procedureIds);
        return result;
    }

    @Transactional
    public Map<String, Object> update(String id, Map<String, Object> data) {
        Long entityId = Long.parseLong(id);
        WorkingPlanEntity entity = planRepository.findById(entityId)
                .orElseThrow(() -> new RuntimeException("工艺路线不存在: id=" + id));
        applyData(entity, data);
        entity = planRepository.save(entity);

        // 重建工序关联
        planProcRepository.deleteByPlanId(entityId);
        List<?> procedureIds = (List<?>) data.get("procedureIds");
        if (procedureIds != null && !procedureIds.isEmpty()) {
            createProcedureRelations(entityId, procedureIds);
        }

        Map<String, Object> result = toMap(entity);
        result.put("procedureIds", procedureIds);
        return result;
    }

    @Transactional
    public void delete(String id) {
        Long entityId = Long.parseLong(id);
        planProcRepository.deleteByPlanId(entityId);
        planRepository.deleteById(entityId);
        log.info("工艺路线已删除: id={}", id);
    }

    private void createProcedureRelations(Long planId, List<?> procedureIds) {
        for (int i = 0; i < procedureIds.size(); i++) {
            PlanProcedureEntity rel = new PlanProcedureEntity();
            rel.setPlanId(planId);
            rel.setProcedureId(toLong(procedureIds.get(i)));
            // 设置下一工序 ID（形成链表）
            if (i + 1 < procedureIds.size()) {
                rel.setNextProcedureId(toLong(procedureIds.get(i + 1)));
            }
            planProcRepository.save(rel);
        }
        log.info("已创建 {} 条工序关联关系", procedureIds.size());
    }

    private void applyData(WorkingPlanEntity entity, Map<String, Object> data) {
        if (data.containsKey("WorkingPlanName")) entity.setWorkingPlanName(str(data.get("WorkingPlanName")));
        if (data.containsKey("Operator")) entity.setOperator(str(data.get("Operator")));
        if (data.containsKey("OperatorTime")) entity.setOperatorTime(str(data.get("OperatorTime")));
        if (data.containsKey("EqUseStatus")) entity.setEqUseStatus(str(data.get("EqUseStatus")));
        if (data.containsKey("version")) entity.setVersion(str(data.get("version")));
        if (data.containsKey("description")) entity.setDescription(str(data.get("description")));
    }

    private Map<String, Object> toMap(WorkingPlanEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("WorkingPlanId", e.getWorkingPlanId());
        m.put("WorkingPlanName", e.getWorkingPlanName());
        m.put("Operator", e.getOperator());
        m.put("OperatorTime", e.getOperatorTime());
        m.put("EqUseStatus", e.getEqUseStatus());
        m.put("version", e.getVersion() != null ? e.getVersion() : "1.0");
        m.put("description", e.getDescription() != null ? e.getDescription() : "");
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
