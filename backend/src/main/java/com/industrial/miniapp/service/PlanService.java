package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 工艺路线管理服务
 * <p>
 * WorkingPlan 与 WorkingProcedure 通过「关系实体」WorkingPlan_Procedure 关联。
 * 前端传入的 procedureIds 有序数组需拆分存入关系实体。
 * <p>
 * 前端字段 → xDM-F 字段映射：
 *   WorkingPlanId   → workingPlanId     (大小写差异)
 *   WorkingPlanName → workingPlanName   (大小写差异)
 *   Operator        → operator          (大小写差异)
 *   OperatorTime    → operatorTime      (大小写差异)
 *   EqUseStatus     → eqUseStatus       (大小写差异)
 *   version         → ⚠ xDM-F 模型中无此字段（需自定义扩展）
 *   description     → ⚠ xDM-F 模型中无此字段（需自定义扩展）
 *   procedureIds    → 拆分写入 WorkingPlan_Procedure 关系表
 * <p>
 * WorkingPlan_Procedure 关系字段:
 *   source          → WorkingPlan 引用
 *   target          → WorkingProcedure 引用
 *   plan_Id         → 工艺路线 ID
 *   procedure_Id    → 工序 ID
 *   next_Procedure_Id → 下一工序 ID（用于表示执行顺序）
 * <p>
 * xDM-F 端点对应：
 *   查询列表       → POST WorkingPlan/count（获取总数/列表）
 *   创建工艺路线   → POST WorkingPlan/batchUpdate + WorkingPlan_Procedure 关系创建
 *   更新工艺路线   → POST WorkingPlan/updateByCondition + 关系重建
 *   删除工艺路线   → POST WorkingPlan/batchLogicalDelete + 关系删除
 *   查询关联工序   → POST WorkingPlan_Procedure/list
 */
@Slf4j
@Service
public class PlanService {

    private final XdmFClient xdmfClient;

    private static final String PLAN_ENTITY = "WorkingPlan";
    private static final String REL_ENTITY = "WorkingPlan_Procedure";

    /** 工艺路线编号自增计数器（顺序递增: 1, 2, 3 ...） */
    private static final java.util.concurrent.atomic.AtomicLong workingPlanIdCounter =
            new java.util.concurrent.atomic.AtomicLong(1);

    public PlanService(XdmFClient xdmfClient) {
        this.xdmfClient = xdmfClient;
    }

    /**
     * 启动时从 xDM-F 查询已有最大编号，避免重启后编号从1重复
     */
    @jakarta.annotation.PostConstruct
    public void initCounter() {
        try {
            List<Map<String, Object>> all = xdmfClient.query(PLAN_ENTITY, "find", new ArrayList<>());
            long maxId = 0;
            for (Map<String, Object> item : all) {
                Object planId = item.get("workingPlanId");
                if (planId != null) {
                    try {
                        long val = Long.parseLong(String.valueOf(planId));
                        if (val > maxId) maxId = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (maxId > 0) {
                workingPlanIdCounter.set(maxId + 1);
                log.info("工艺路线编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
            }
        } catch (Exception e) {
            log.warn("工艺路线编号计数器初始化失败（将从1开始）: {}", e.getMessage());
        }
    }

    /**
     * 查询工艺路线列表（含关联的工序ID数组）
     * xDM-F:
     *   1. POST WorkingPlan/query 查询所有工艺路线
     *   2. POST WorkingPlan_Procedure/list 查询每条路线关联的工序
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> list(String keyword) {
        // 1. 查询所有工艺路线（使用 find 端点返回完整对象列表，query 端点不含业务字段）
        List<Map<String, Object>> conditions = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            conditions.add(XdmFClient.like("workingPlanName", keyword));
        }

        List<Map<String, Object>> planData = xdmfClient.query(PLAN_ENTITY, "find", conditions);

        // 2. 查询所有关系记录（使用 find 端点，返回完整字段）
        List<Map<String, Object>> relData = xdmfClient.query(REL_ENTITY, "find", new ArrayList<>());
        log.info("查询到 {} 条工艺路线-工序关系记录", relData.size());
        if (!relData.isEmpty()) {
            log.info("关系记录示例: {}", relData.get(0));
        }

        // 3. 将关系数据按 source (WorkingPlan) id 分组
        Map<String, List<Map<String, Object>>> relGrouped = relData.stream()
                .collect(Collectors.groupingBy(rel -> {
                    // 首先尝试通过 source.id 分组
                    Object source = rel.get("source");
                    if (source instanceof Map) {
                        return String.valueOf(((Map<?, ?>) source).get("id"));
                    }
                    // 回退到 plan_Id
                    return String.valueOf(rel.getOrDefault("plan_Id", ""));
                }));

        // 4. 组装最终结果
        return planData.stream()
                .map(plan -> {
                    Map<String, Object> fe = toFrontendFormat(plan);
                    String planXdmfId = String.valueOf(plan.get("id"));

                    // 通过 source.id (plan的xdmfId) 查找关联工序
                    List<Map<String, Object>> rels = relGrouped.getOrDefault(planXdmfId, Collections.emptyList());

                    // 提取 target 引用中的工序 xdmf id（即前端使用的 proc.id）
                    List<Object> procedureIds = new ArrayList<>();
                    for (Map<String, Object> rel : rels) {
                        Object target = rel.get("target");
                        if (target instanceof Map) {
                            Object targetId = ((Map<?, ?>) target).get("id");
                            if (targetId != null) {
                                procedureIds.add(targetId);
                            }
                        } else {
                            // 回退：使用 procedure_Id 字段
                            Object procId = rel.get("procedure_Id");
                            if (procId != null) {
                                procedureIds.add(procId);
                            }
                        }
                    }
                    fe.put("procedureIds", procedureIds);

                    return fe;
                })
                .collect(Collectors.toList());
    }

    /**
     * 创建工艺路线
     * xDM-F:
     *   1. POST WorkingPlan/batchUpdate 创建主记录
     *   2. 创建 WorkingPlan_Procedure 关系记录
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> create(Map<String, Object> frontendData) {
        // 自动生成工艺路线编号（WorkingPlanId）
        Object planIdVal = frontendData.get("WorkingPlanId");
        if (planIdVal == null || String.valueOf(planIdVal).isBlank() || "null".equals(String.valueOf(planIdVal))) {
            long newId = workingPlanIdCounter.getAndIncrement();
            frontendData.put("WorkingPlanId", newId);
            log.info("自动生成工艺路线编号 WorkingPlanId={}", newId);
        }

        // 1. 创建 WorkingPlan 主记录（使用 create 端点而非 batchUpdate）
        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);

        Map<String, Object> createdPlan = xdmfClient.create(PLAN_ENTITY, "create", xdmfDto);
        String planXdmfId = String.valueOf(createdPlan.get("id"));
        Object planId = createdPlan.get("workingPlanId");

        // 2. 创建工序关联关系
        List<?> procedureIds = (List<?>) frontendData.get("procedureIds");
        if (procedureIds != null && !procedureIds.isEmpty()) {
            createProcedureRelations(planXdmfId, planId, procedureIds);
        }

        Map<String, Object> result = toFrontendFormat(createdPlan);
        result.put("procedureIds", procedureIds);
        return result;
    }

    /**
     * 更新工艺路线
     * xDM-F:
     *   1. POST WorkingPlan/updateByCondition 更新主记录
     *   2. 删除旧的 WorkingPlan_Procedure 关系
     *   3. 创建新的 WorkingPlan_Procedure 关系
     *
     * @param xdmfId xDM-F 内部 id
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> update(String xdmfId, Map<String, Object> frontendData) {
        // 1. 更新主记录
        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);
        xdmfDto.put("id", xdmfId);

        Map<String, Object> updateParams = new HashMap<>();
        updateParams.put("dto", xdmfDto);
        // condition: 按 id 匹配
        Map<String, Object> condition = new HashMap<>();
        condition.put("conditionName", "id");
        condition.put("operator", "=");
        condition.put("conditionValues", List.of(xdmfId));
        updateParams.put("condition", condition);

        xdmfClient.call(PLAN_ENTITY, "updateByCondition", updateParams);

        // 2. 删除旧的关联关系（使用 xdmfId 查找关系）
        Object workingPlanId = frontendData.get("WorkingPlanId");
        deleteProcedureRelations(xdmfId, workingPlanId);

        // 3. 创建新的关联关系
        List<?> procedureIds = (List<?>) frontendData.get("procedureIds");
        if (procedureIds != null && !procedureIds.isEmpty()) {
            createProcedureRelations(xdmfId, workingPlanId, procedureIds);
        }

        Map<String, Object> result = toFrontendFormat(xdmfDto);
        result.put("procedureIds", procedureIds);
        return result;
    }

    /**
     * 删除工艺路线
     * xDM-F:
     *   1. 删除 WorkingPlan_Procedure 关系
     *   2. POST WorkingPlan/batchLogicalDelete 删除主记录
     *
     * @param xdmfId xDM-F 内部 id
     */
    public void delete(String xdmfId) {
        // 1. 先删除关联的工序关系
        deleteProcedureRelations(xdmfId, null);

        // 2. 删除主记录（使用 logicalDelete 而非 batchLogicalDelete，避免 params 格式问题）
        xdmfClient.logicalDelete(PLAN_ENTITY, "logicalDelete", xdmfId, "xdmAdmin");
        log.info("工艺路线已删除: xDM-F id={}", xdmfId);
    }

    // ==================== 关系管理内部方法 ====================

    /**
     * 创建工艺路线与工序的关联关系
     * 使用 WorkingPlan_Procedure/create 端点
     * source=WorkingPlan, target=WorkingProcedure
     */
    private void createProcedureRelations(String planXdmfId, Object planId, List<?> procedureIds) {
        for (int i = 0; i < procedureIds.size(); i++) {
            Object procId = procedureIds.get(i);

            Map<String, Object> relDto = new LinkedHashMap<>();
            // source = WorkingPlan 引用
            relDto.put("source", Map.of("id", planXdmfId, "clazz", "WorkingPlan"));
            // target = WorkingProcedure 引用（需要 xDM-F 内部 id）
            relDto.put("target", Map.of("id", String.valueOf(procId), "clazz", "WorkingProcedure"));

            try {
                xdmfClient.create(REL_ENTITY, "create", relDto);
            } catch (Exception e) {
                log.warn("创建工序关系失败: planId={}, procedureId={}, error={}", planId, procId, e.getMessage());
            }
        }
        log.info("已创建 {} 条工序关联关系", procedureIds.size());
    }

    /**
     * 删除工艺路线关联的所有工序关系
     * 通过 find 查找 source.id = planXdmfId 的关系，然后逐个删除
     */
    @SuppressWarnings("unchecked")
    private void deleteProcedureRelations(String planXdmfId, Object planId) {
        try {
            // 使用 find 端点查找关系
            List<Map<String, Object>> conditions = List.of(
                    XdmFClient.eq("source.id", planXdmfId)
            );
            List<Map<String, Object>> rels = xdmfClient.query(REL_ENTITY, "find", conditions);

            if (!rels.isEmpty()) {
                for (Map<String, Object> rel : rels) {
                    String relId = String.valueOf(rel.get("id"));
                    if (!"null".equals(relId)) {
                        try {
                            xdmfClient.logicalDelete(REL_ENTITY, "delete", relId, null);
                        } catch (Exception e) {
                            log.warn("删除工序关系失败: relId={}, error={}", relId, e.getMessage());
                        }
                    }
                }
                log.info("删除 {} 条工序关联关系", rels.size());
            }
        } catch (Exception e) {
            log.warn("删除工序关系查询失败: {}", e.getMessage());
        }
    }

    /**
     * 从关系记录中提取有序的工序 ID 列表
     * WorkingPlan_Procedure 使用 next_Procedure_Id 形成链表
     */
    private List<Object> extractOrderedProcedureIds(List<Map<String, Object>> rels) {
        if (rels.isEmpty()) return Collections.emptyList();

        // 构建 procedureId → nextProcedureId 的映射
        Map<Object, Object> nextMap = new HashMap<>();
        Set<Object> allProcIds = new LinkedHashSet<>();
        Set<Object> hasNext = new HashSet<>();

        for (Map<String, Object> rel : rels) {
            Object procId = rel.get("procedure_Id");
            Object nextId = rel.get("next_Procedure_Id");
            if (procId != null) {
                allProcIds.add(procId);
                if (nextId != null) {
                    nextMap.put(procId, nextId);
                    hasNext.add(nextId);
                }
            }
        }

        // 找到起始节点（没有被任何其他节点指向的节点）
        Object start = allProcIds.stream()
                .filter(id -> !hasNext.contains(id))
                .findFirst()
                .orElse(allProcIds.iterator().next());

        // 按链表顺序遍历
        List<Object> ordered = new ArrayList<>();
        Object current = start;
        Set<Object> visited = new HashSet<>();
        while (current != null && !visited.contains(current)) {
            ordered.add(current);
            visited.add(current);
            current = nextMap.get(current);
        }

        // 添加未被链表覆盖的工序（容错）
        for (Object id : allProcIds) {
            if (!visited.contains(id)) {
                ordered.add(id);
            }
        }

        return ordered;
    }

    // ==================== 字段映射 ====================

    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        // 使用 xDM-F 内部 id 作为前端主键
        fe.put("id", xdmf.get("id"));
        fe.put("WorkingPlanId", xdmf.get("workingPlanId"));
        fe.put("WorkingPlanName", xdmf.get("workingPlanName"));
        fe.put("Operator", xdmf.get("operator"));
        fe.put("OperatorTime", xdmf.get("operatorTime"));
        fe.put("EqUseStatus", xdmf.get("eqUseStatus"));
        fe.put("version", xdmf.getOrDefault("version", "1.0"));
        fe.put("description", xdmf.getOrDefault("description", ""));
        return fe;
    }

    private Map<String, Object> toXdmFFormat(Map<String, Object> fe) {
        Map<String, Object> xdmf = new LinkedHashMap<>();
        // workingPlanId: int64, 仅在非 null 时传入
        Object planId = fe.get("WorkingPlanId");
        if (planId != null) {
            xdmf.put("workingPlanId", toLong(planId));
        }
        if (fe.containsKey("WorkingPlanName"))  xdmf.put("workingPlanName", fe.get("WorkingPlanName"));
        if (fe.containsKey("Operator"))         xdmf.put("operator", fe.get("Operator"));
        // operatorTime: date-time (ISO 8601)
        if (fe.containsKey("OperatorTime")) {
            xdmf.put("operatorTime", toDateTime(fe.get("OperatorTime")));
        }
        if (fe.containsKey("EqUseStatus"))      xdmf.put("eqUseStatus", fe.get("EqUseStatus"));
        return xdmf;
    }

    /**
     * 将日期字符串转为 xDM-F 接受的 date-time 格式
     * xDM-F 不接受 Z 后缀，需要使用 +0000 偏移格式
     */
    private String toDateTime(Object dateVal) {
        if (dateVal == null) return null;
        String s = dateVal.toString().trim();
        if (s.isEmpty()) return null;
        if (s.contains("+0000")) return s;
        if (s.endsWith("Z")) {
            return s.substring(0, s.length() - 1) + ".000+0000";
        }
        if (s.contains("T")) return s;
        try {
            LocalDate.parse(s, DateTimeFormatter.ISO_LOCAL_DATE);
            return s + "T00:00:00.000+0000";
        } catch (Exception e) {
            log.warn("日期格式转换失败: {}", s);
            return s;
        }
    }

    /**
     * 将数值转为 Long
     */
    private Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try {
            return Long.parseLong(val.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
