package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 设备管理服务
 * <p>
 * 前端字段 → xDM-F 字段映射：
 *   equipmentId    → equipmentId     (一致)
 *   equipmentname  → equipmentname   (一致)
 *   manufacturer   → manufacturer    (一致)
 *   brand          → brand           (一致)
 *   spec_model     → spec_Model      (注意大小写)
 *   supplier       → supplier        (一致)
 *   production_date→ production_Date  (注意大小写)
 *   servicelife    → servicelife     (一致)
 *   depreciationmethod → depreciationmethod (一致)
 *   Location       → location        (注意大小写)
 *   techParams     → 扩展字段（xDM-F 模型中暂无，需在 xDM-F 中添加自定义属性）
 *   spareParts     → 扩展字段（同上）
 * <p>
 * xDM-F 端点对应：
 *   查询列表 → POST Equipment/query
 *   创建设备 → POST Equipment/create
 *   批量保存 → POST Equipment/saveAll (支持创建和更新)
 *   删除设备 → POST Equipment/logicalDelete
 */
@Slf4j
@Service
public class EquipmentService {

    private final XdmFClient xdmfClient;

    /** xDM-F 实体名称 */
    private static final String ENTITY = "Equipment";

    /** 设备编码自增计数器（顺序递增: 1, 2, 3 ...） */
    private static final java.util.concurrent.atomic.AtomicLong equipmentIdCounter =
            new java.util.concurrent.atomic.AtomicLong(1);

    public EquipmentService(XdmFClient xdmfClient) {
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
                Object eqId = item.get("equipmentId");
                if (eqId != null) {
                    try {
                        long val = Long.parseLong(String.valueOf(eqId));
                        if (val > maxId) maxId = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (maxId > 0) {
                equipmentIdCounter.set(maxId + 1);
                log.info("设备编码计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
            }
        } catch (Exception e) {
            log.warn("设备编码计数器初始化失败（将从1开始）: {}", e.getMessage());
        }
    }

    /**
     * 查询设备列表
     * xDM-F: POST Equipment/find
     * 注意: query 端点返回 EquipmentQueryViewDTO（无业务字段）
     *       find  端点返回 EquipmentViewDTO（包含所有业务字段）
     *
     * @param keyword 搜索关键字（按设备名称/编码模糊搜索）
     * @return 设备列表（已转换为前端字段格式）
     */
    public List<Map<String, Object>> list(String keyword) {
        List<Map<String, Object>> conditions = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            // 按设备名称模糊搜索
            conditions.add(XdmFClient.like("equipmentname", keyword));
        }

        List<Map<String, Object>> xdmfList = xdmfClient.query(ENTITY, "find", conditions);

        // 转换字段名：xDM-F → 前端
        return xdmfList.stream()
                .map(this::toFrontendFormat)
                .collect(Collectors.toList());
    }

    /**
     * 创建设备
     * xDM-F: POST Equipment/create
     */
    public Map<String, Object> create(Map<String, Object> frontendData) {
        // 自动生成设备编码（equipmentId）
        if (frontendData.get("equipmentId") == null || 
            String.valueOf(frontendData.get("equipmentId")).isBlank() ||
            "null".equals(String.valueOf(frontendData.get("equipmentId")))) {
            long newId = equipmentIdCounter.getAndIncrement();
            frontendData.put("equipmentId", newId);
            log.info("自动生成设备编码 equipmentId={}", newId);
        }
        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);
        Map<String, Object> result = xdmfClient.create(ENTITY, "create", xdmfDto);
        return toFrontendFormat(result);
    }

    /**
     * 更新设备
     * xDM-F: POST Equipment/update
     *
     * @param xdmfId xDM-F 内部 id
     * @param frontendData 更新数据
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> update(String xdmfId, Map<String, Object> frontendData) {
        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);
        xdmfDto.put("id", xdmfId);

        Map<String, Object> response = xdmfClient.call(ENTITY, "update", xdmfDto);

        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            Object errors = response.get("errors");
            if (errors == null) errors = response.get("error");
            if (errors == null) errors = response.get("message");
            log.error("设备更新失败 | result={} | errors={} | 完整响应: {}", result, errors, response);
            throw new RuntimeException("设备更新失败: " + (errors != null ? errors : "result=" + result));
        }

        Object data = response.get("data");
        if (data instanceof Map) {
            return toFrontendFormat((Map<String, Object>) data);
        }
        if (data instanceof List && !((List<?>) data).isEmpty()) {
            return toFrontendFormat((Map<String, Object>) ((List<?>) data).get(0));
        }
        throw new RuntimeException("设备更新失败: 返回数据为空");
    }

    /**
     * 删除设备
     * xDM-F: POST Equipment/logicalDelete
     */
    public void delete(String xdmfId) {
        xdmfClient.logicalDelete(ENTITY, "logicalDelete", xdmfId, null);
    }

    // ==================== 内部方法 ====================

    /**
     * xDM-F 响应 → 前端格式
     * 主要处理字段名大小写差异
     */
    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        // 使用 xDM-F 内部 id 作为前端主键
        fe.put("id", xdmf.get("id"));
        fe.put("equipmentId", xdmf.get("equipmentId"));
        fe.put("equipmentname", xdmf.get("equipmentname"));
        fe.put("manufacturer", xdmf.get("manufacturer"));
        fe.put("brand", xdmf.get("brand"));
        fe.put("spec_model", xdmf.get("spec_Model"));           // xDM-F: spec_Model
        fe.put("supplier", xdmf.get("supplier"));
        fe.put("production_date", xdmf.get("production_Date"));  // xDM-F: production_Date
        fe.put("servicelife", xdmf.get("servicelife"));
        fe.put("depreciationmethod", xdmf.get("depreciationmethod"));
        fe.put("Location", xdmf.get("location"));                // xDM-F: location → 前端: Location
        fe.put("techParams", xdmf.getOrDefault("techParams", ""));
        fe.put("spareParts", xdmf.getOrDefault("spareParts", ""));
        return fe;
    }

    /**
     * 前端格式 → xDM-F 请求格式
     */
    private Map<String, Object> toXdmFFormat(Map<String, Object> fe) {
        Map<String, Object> xdmf = new LinkedHashMap<>();
        // equipmentId: int64, 仅在非 null 时传入
        Object eqId = fe.get("equipmentId");
        if (eqId != null) {
            xdmf.put("equipmentId", toLong(eqId));
        }
        if (fe.containsKey("equipmentname"))     xdmf.put("equipmentname", fe.get("equipmentname"));
        if (fe.containsKey("manufacturer"))      xdmf.put("manufacturer", fe.get("manufacturer"));
        if (fe.containsKey("brand"))             xdmf.put("brand", fe.get("brand"));
        if (fe.containsKey("spec_model"))        xdmf.put("spec_Model", fe.get("spec_model"));
        if (fe.containsKey("supplier"))          xdmf.put("supplier", fe.get("supplier"));
        // production_Date: date-time (ISO 8601), 前端传 "2026-02-28" 需转为 "2026-02-28T00:00:00Z"
        if (fe.containsKey("production_date")) {
            xdmf.put("production_Date", toDateTime(fe.get("production_date")));
        }
        // servicelife: int64
        if (fe.containsKey("servicelife")) {
            xdmf.put("servicelife", toLong(fe.get("servicelife")));
        }
        if (fe.containsKey("depreciationmethod"))xdmf.put("depreciationmethod", fe.get("depreciationmethod"));
        if (fe.containsKey("Location"))          xdmf.put("location", fe.get("Location"));
        // 注意: techParams、spareParts 不在 xDM-F EquipmentCreateDTO 模型中，不发送
        // 移除值为空字符串的字段，避免 xDM-F 校验失败
        xdmf.entrySet().removeIf(e -> e.getValue() instanceof String && ((String) e.getValue()).isBlank());
        return xdmf;
    }

    /**
     * 将日期字符串转为 xDM-F 接受的 date-time 格式
     * "2026-02-28" → "2026-02-28T00:00:00.000+0000"
     * xDM-F 不接受 ISO 8601 的 Z 后缀，需要使用 +0000 偏移格式
     */
    private String toDateTime(Object dateVal) {
        if (dateVal == null) return null;
        String s = dateVal.toString().trim();
        if (s.isEmpty()) return null;
        // 已包含 +0000 格式则直接返回
        if (s.contains("+0000")) return s;
        // 将 Z 后缀替换为 +0000
        if (s.endsWith("Z")) {
            s = s.substring(0, s.length() - 1) + ".000+0000";
            return s;
        }
        // 已包含 T 但不是 Z 结尾（可能是其他时区）
        if (s.contains("T")) return s;
        // 纯日期 "2026-02-28" → "2026-02-28T00:00:00.000+0000"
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
