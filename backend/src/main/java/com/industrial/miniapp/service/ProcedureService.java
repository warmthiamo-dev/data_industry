package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 工序管理服务
 * <p>
 * 前端字段 → xDM-F 字段映射：
 *   ProcessId    → processId     (大小写差异)
 *   ProcessName  → processName   (大小写差异)
 *   processStep  → processStep   (一致)
 *   Operator     → operator      (大小写差异)
 *   StartTime    → startTime     (大小写差异)
 *   EndTime      → endTime       (大小写差异)
 *   Pro_Teq      → pro_Teq       (大小写差异: P→p)
 * <p>
 * xDM-F 端点对应：
 *   查询列表 → POST WorkingProcedure/statics
 *   创建工序 → POST WorkingProcedure/create
 *   更新工序 → POST WorkingProcedure/updateByCondition（按条件更新）
 *              或 POST WorkingProcedure/update（按 id 更新）
 *   删除工序 → POST WorkingProcedure/delete
 */
@Slf4j
@Service
public class ProcedureService {

    private final XdmFClient xdmfClient;

    private static final String ENTITY = "WorkingProcedure";
    private static final String PROC_EQ_REL = "WorkingProcedure_Equipment";

    /** 工序编号自增计数器（顺序递增: 1, 2, 3 ...） */
    private static final java.util.concurrent.atomic.AtomicLong processIdCounter =
            new java.util.concurrent.atomic.AtomicLong(1);

    public ProcedureService(XdmFClient xdmfClient) {
        this.xdmfClient = xdmfClient;
    }

    /**
     * 启动时从 xDM-F 查询已有最大编号，避免重启后编号从1重复
     */
    @jakarta.annotation.PostConstruct
    public void initCounter() {
        try {
            List<Map<String, Object>> all = xdmfClient.query(ENTITY, "find", new ArrayList<>());
            long maxId = 0;
            for (Map<String, Object> item : all) {
                Object procId = item.get("processId");
                if (procId != null) {
                    try {
                        long val = Long.parseLong(String.valueOf(procId));
                        if (val > maxId) maxId = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (maxId > 0) {
                processIdCounter.set(maxId + 1);
                log.info("工序编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
            }
        } catch (Exception e) {
            log.warn("工序编号计数器初始化失败（将从1开始）: {}", e.getMessage());
        }
    }

    /**
     * 查询工序列表（含关联的设备信息）
     * xDM-F: POST WorkingProcedure/find
     * 注意: query 端点返回 WorkingProcedureQueryViewDTO（无业务字段）
     *       find  端点返回 WorkingProcedureViewDTO（包含所有业务字段）
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> list(String keyword) {
        List<Map<String, Object>> conditions = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            conditions.add(XdmFClient.like("processName", keyword));
        }

        List<Map<String, Object>> xdmfList = xdmfClient.query(ENTITY, "find", conditions);

        // 查询所有工序-设备关系
        Map<String, List<Map<String, Object>>> eqRelMap = queryAllEquipmentRelations();

        return xdmfList.stream()
                .map(proc -> {
                    Map<String, Object> fe = toFrontendFormat(proc);
                    // 将关联的设备ID列表附加到前端数据
                    String procXdmfId = String.valueOf(proc.get("id"));
                    List<Map<String, Object>> rels = eqRelMap.getOrDefault(procXdmfId, Collections.emptyList());
                    List<String> equipmentIds = rels.stream()
                            .map(rel -> {
                                Object target = rel.get("target");
                                if (target instanceof Map) {
                                    return String.valueOf(((Map<?, ?>) target).get("id"));
                                }
                                return null;
                            })
                            .filter(Objects::nonNull)
                            .collect(Collectors.toList());
                    fe.put("equipmentIds", equipmentIds);
                    return fe;
                })
                .collect(Collectors.toList());
    }

    /**
     * 创建工序（含关联设备）
     * xDM-F: POST WorkingProcedure/create
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> create(Map<String, Object> frontendData) {
        // 自动生成工序编号（ProcessId）
        Object procIdVal = frontendData.get("ProcessId");
        if (procIdVal == null || String.valueOf(procIdVal).isBlank() || "null".equals(String.valueOf(procIdVal))) {
            long newId = processIdCounter.getAndIncrement();
            frontendData.put("ProcessId", newId);
            log.info("自动生成工序编号 ProcessId={}", newId);
        }

        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);
        Map<String, Object> result = xdmfClient.create(ENTITY, "create", xdmfDto);
        String procXdmfId = String.valueOf(result.get("id"));

        // 创建工序-设备关系
        List<?> equipmentIds = (List<?>) frontendData.get("equipmentIds");
        if (equipmentIds != null && !equipmentIds.isEmpty()) {
            createEquipmentRelations(procXdmfId, equipmentIds);
        }

        Map<String, Object> fe = toFrontendFormat(result);
        fe.put("equipmentIds", equipmentIds != null ? equipmentIds : Collections.emptyList());
        return fe;
    }

    /**
     * 更新工序（含关联设备重建）
     * xDM-F: POST WorkingProcedure/update
     *
     * @param xdmfId xDM-F 内部 id
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> update(String xdmfId, Map<String, Object> frontendData) {
        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);
        xdmfDto.put("id", xdmfId);
        // 添加 modifier 避免 checkermodifernotsame 错误
        xdmfDto.put("modifier", "xdmAdmin");

        // 使用 batchUpdate 接口（不校验 modifier 一致性）
        List<Map<String, Object>> objects = new java.util.ArrayList<>();
        objects.add(xdmfDto);
        Map<String, Object> response = xdmfClient.call(ENTITY, "batchUpdate", objects);

        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            String errMsg = response.get("error_msg") != null ? String.valueOf(response.get("error_msg")) : String.valueOf(response.get("errors"));
            log.error("工序更新失败 | result={} | error_msg={} | 完整响应: {}", result, errMsg, response);
            throw new RuntimeException("工序更新失败: " + errMsg);
        }

        // 重建设备关系：先删除旧的，再创建新的
        deleteEquipmentRelations(xdmfId);
        List<?> equipmentIds = (List<?>) frontendData.get("equipmentIds");
        if (equipmentIds != null && !equipmentIds.isEmpty()) {
            createEquipmentRelations(xdmfId, equipmentIds);
        }

        Object data = response.get("data");
        Map<String, Object> fe;
        if (data instanceof List && !((List<?>) data).isEmpty()) {
            fe = toFrontendFormat((Map<String, Object>) ((List<?>) data).get(0));
        } else if (data instanceof Map) {
            fe = toFrontendFormat((Map<String, Object>) data);
        } else {
            // 更新成功但无返回数据，重新查询
            List<Map<String, Object>> found = xdmfClient.query(ENTITY, "find",
                    List.of(XdmFClient.eq("id", xdmfId)));
            if (!found.isEmpty()) {
                fe = toFrontendFormat(found.get(0));
            } else {
                throw new RuntimeException("工序更新失败: 返回数据为空");
            }
        }
        fe.put("equipmentIds", equipmentIds != null ? equipmentIds : Collections.emptyList());
        return fe;
    }

    /**
     * 删除工序（含关联设备关系）
     * xDM-F: POST WorkingProcedure/delete
     *
     * @param xdmfId xDM-F 内部 id
     */
    public void delete(String xdmfId) {
        // 先删除关联的设备关系
        deleteEquipmentRelations(xdmfId);
        // 使用 logicalDelete 封装方法，自动检查 SUCCESS，modifier 使用 xdmAdmin
        xdmfClient.logicalDelete(ENTITY, "delete", xdmfId, "xdmAdmin");
    }

    // ==================== 设备关系管理 ====================

    /**
     * 查询所有工序-设备关系，按 source.id (工序xdmfId) 分组
     */
    @SuppressWarnings("unchecked")
    private Map<String, List<Map<String, Object>>> queryAllEquipmentRelations() {
        try {
            Map<String, Object> queryParams = new HashMap<>();
            queryParams.put("isNeedTotal", false);
            queryParams.put("curPage", 1);
            queryParams.put("pageSize", 10000);

            Map<String, Object> response = xdmfClient.callPaged(PROC_EQ_REL, "list", queryParams, 1, 10000);
            List<Map<String, Object>> relData = (List<Map<String, Object>>)
                    response.getOrDefault("data", Collections.emptyList());

            return relData.stream()
                    .collect(Collectors.groupingBy(rel -> {
                        Object source = rel.get("source");
                        if (source instanceof Map) {
                            return String.valueOf(((Map<?, ?>) source).get("id"));
                        }
                        return "";
                    }));
        } catch (Exception e) {
            log.warn("查询工序-设备关系失败: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * 创建工序-设备关联关系
     * WorkingProcedure_Equipment: source=WorkingProcedure, target=Equipment
     */
    private void createEquipmentRelations(String procXdmfId, List<?> equipmentIds) {
        for (Object eqId : equipmentIds) {
            Map<String, Object> relDto = new LinkedHashMap<>();
            relDto.put("source", Map.of("id", procXdmfId, "clazz", "WorkingProcedure"));
            relDto.put("target", Map.of("id", String.valueOf(eqId), "clazz", "Equipment"));
            try {
                xdmfClient.create(PROC_EQ_REL, "create", relDto);
            } catch (Exception e) {
                log.warn("创建工序-设备关系失败: procId={}, eqId={}, error={}", procXdmfId, eqId, e.getMessage());
            }
        }
        log.info("已创建 {} 条工序-设备关联关系 (工序={})", equipmentIds.size(), procXdmfId);
    }

    /**
     * 删除工序关联的所有设备关系
     */
    @SuppressWarnings("unchecked")
    private void deleteEquipmentRelations(String procXdmfId) {
        try {
            // 通过 queryRelationship 查询该工序关联的所有设备关系
            Map<String, Object> queryParams = new HashMap<>();
            queryParams.put("isNeedTotal", false);
            queryParams.put("curPage", 1);
            queryParams.put("pageSize", 100);

            Map<String, Object> filter = new HashMap<>();
            filter.put("joiner", "and");
            filter.put("conditions", List.of(
                    XdmFClient.eq("source.id", procXdmfId)
            ));
            queryParams.put("filter", filter);

            Map<String, Object> response = xdmfClient.callPaged(PROC_EQ_REL, "find", queryParams, 1, 100);
            Object data = response.get("data");
            List<Map<String, Object>> rels = new ArrayList<>();
            if (data instanceof List) {
                rels = (List<Map<String, Object>>) data;
            } else if (data instanceof Map) {
                // 可能是分页包装
                Map<String, Object> dataMap = (Map<String, Object>) data;
                for (String key : List.of("pageRecords", "results", "data", "items", "records", "list")) {
                    Object inner = dataMap.get(key);
                    if (inner instanceof List) {
                        rels = (List<Map<String, Object>>) inner;
                        break;
                    }
                }
            }

            if (!rels.isEmpty()) {
                List<String> relIds = rels.stream()
                        .map(r -> String.valueOf(r.get("id")))
                        .filter(id -> !"null".equals(id))
                        .collect(Collectors.toList());
                if (!relIds.isEmpty()) {
                    // 逐个删除关系实体
                    for (String relId : relIds) {
                        try {
                            xdmfClient.logicalDelete(PROC_EQ_REL, "delete", relId, null);
                        } catch (Exception e) {
                            log.warn("删除工序-设备关系失败: relId={}, error={}", relId, e.getMessage());
                        }
                    }
                    log.info("删除 {} 条工序-设备关联关系 (工序={})", relIds.size(), procXdmfId);
                }
            }
        } catch (Exception e) {
            log.warn("删除工序-设备关系查询失败: {}", e.getMessage());
        }
    }

    // ==================== 内部方法 ====================

    /**
     * xDM-F → 前端格式
     */
    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        // 使用 xDM-F 内部 id 作为前端主键
        fe.put("id", xdmf.get("id"));
        fe.put("ProcessId", xdmf.get("processId"));
        fe.put("ProcessName", xdmf.get("processName"));
        fe.put("processStep", xdmf.get("processStep"));
        fe.put("Operator", xdmf.get("operator"));
        fe.put("StartTime", xdmf.get("startTime"));
        fe.put("EndTime", xdmf.get("endTime"));
        fe.put("Pro_Teq", xdmf.get("pro_Teq"));
        return fe;
    }

    /**
     * 前端格式 → xDM-F
     */
    private Map<String, Object> toXdmFFormat(Map<String, Object> fe) {
        Map<String, Object> xdmf = new LinkedHashMap<>();
        // processId: int64, 仅在非 null 时传入
        Object procId = fe.get("ProcessId");
        if (procId != null) {
            xdmf.put("processId", toLong(procId));
        }
        if (fe.containsKey("ProcessName"))   xdmf.put("processName", fe.get("ProcessName"));
        if (fe.containsKey("processStep"))   xdmf.put("processStep", fe.get("processStep"));
        if (fe.containsKey("Operator"))      xdmf.put("operator", fe.get("Operator"));
        // startTime: date-time (ISO 8601)
        if (fe.containsKey("StartTime")) {
            xdmf.put("startTime", toDateTime(fe.get("StartTime")));
        }
        // endTime: date-time (ISO 8601)
        if (fe.containsKey("EndTime")) {
            xdmf.put("endTime", toDateTime(fe.get("EndTime")));
        }
        if (fe.containsKey("Pro_Teq"))       xdmf.put("pro_Teq", fe.get("Pro_Teq"));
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
