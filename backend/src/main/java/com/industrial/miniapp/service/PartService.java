package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 物料管理服务
 * <p>
 * ⚠ Part 在 xDM-F 中是「版本化实体」，具有 master/branch/version/checkout/checkin 生命周期。
 * 与普通实体（Equipment）不同，Part 的 CRUD 需要使用版本化专用接口。
 * <p>
 * 前端字段 → xDM-F 字段映射：
 *   MaterialId          → materialId         (大小写差异)
 *   MaterialName        → materialName       (大小写差异)
 *   specModel           → specModel          (一致)
 *   Supplier            → supplier           (大小写差异)
 *   stockQuantity       → stockQuantity      (一致)
 *   stockQuantity_unit  → stockQuantity_Unit  (大小写差异，xDM-F 中为 MeasuringUnit 引用对象)
 *   category            → ⚠ xDM-F 模型中无此字段，需扩展或另行管理
 *   version             → version            (由 xDM-F 版本管理系统控制)
 * <p>
 * xDM-F 端点对应：
 *   查询列表 → POST Part/getVersionByMaster（获取版本）或自定义查询
 *   创建物料 → POST Part/checkin（创建新版本化对象）
 *   更新物料 → POST Part/update 或 Part/reviseAndUpdate（修订并更新）
 *   删除物料 → POST Part/logicalDeleteLatestVersion
 */
@Slf4j
@Service
public class PartService {

    private final XdmFClient xdmfClient;

    private static final String ENTITY = "Part";

    /** 物料编号自增计数器（顺序递增: 1, 2, 3 ...） */
    private static final java.util.concurrent.atomic.AtomicLong materialIdCounter =
            new java.util.concurrent.atomic.AtomicLong(1);

    private final com.industrial.miniapp.config.XdmFProperties xdmfProperties;

    public PartService(XdmFClient xdmfClient, com.industrial.miniapp.config.XdmFProperties xdmfProperties) {
        this.xdmfClient = xdmfClient;
        this.xdmfProperties = xdmfProperties;
    }

    /**
     * 启动时从 xDM-F 查询已有最大编号，避免重启后编号从1重复
     */
    @jakarta.annotation.PostConstruct
    public void initCounter() {
        try {
            List<Map<String, Object>> all = xdmfClient.query(ENTITY, "find", new ArrayList<>());
            // 版本去重：只取最新版本来确定最大编号
            all = keepLatestVersions(all);
            long maxId = 0;
            for (Map<String, Object> item : all) {
                Object matId = item.get("materialId");
                if (matId != null) {
                    try {
                        long val = Long.parseLong(String.valueOf(matId));
                        if (val > maxId) maxId = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (maxId > 0) {
                materialIdCounter.set(maxId + 1);
                log.info("物料编号计数器初始化: 当前最大编号={}, 下一个编号={}", maxId, maxId + 1);
            }
        } catch (Exception e) {
            log.warn("物料编号计数器初始化失败（将从1开始）: {}", e.getMessage());
        }
    }

    /**
     * 查询物料列表
     * xDM-F: POST Part/find
     * 注意: query 端点返回 PartQueryViewDTO（无业务字段）
     *       find  端点返回 PartViewDTO（包含所有业务字段）
     */
    public List<Map<String, Object>> list(String keyword) {
        List<Map<String, Object>> conditions = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            conditions.add(XdmFClient.like("materialName", keyword));
        }

        List<Map<String, Object>> xdmfList = xdmfClient.query(ENTITY, "find", conditions);

        // Part 是版本化实体 —— updateAndCheckin 会创建新版本（新 id），旧版本仍保留。
        // 按 masterId 去重，只保留最新版本，避免更新后列表出现重复记录。
        xdmfList = keepLatestVersions(xdmfList);

        return xdmfList.stream()
                .map(this::toFrontendFormat)
                .collect(Collectors.toList());
    }

    // 缓存的默认量纲 ID（从 xDM-F 动态查询获取）
    private volatile String cachedDefaultUnitId = null;

    /**
     * 创建物料
     * xDM-F: POST Part/create（创建新的版本化对象，自动创建 PartMaster + PartBranch）
     *
     * 请求体 PartCreateDTO 必填字段:
     *   - master: PartMasterCreateDTO（可为空对象 {}）
     *   - branch: PartBranchCreateDTO（可为空对象 {}）
     *   - stockQuantity_Unit: ObjectReferenceParamDTO
     */
    public Map<String, Object> create(Map<String, Object> frontendData) {
        // 自动生成物料编号（MaterialId）
        Object matIdVal = frontendData.get("MaterialId");
        if (matIdVal == null || String.valueOf(matIdVal).isBlank() || "null".equals(String.valueOf(matIdVal))) {
            long newId = materialIdCounter.getAndIncrement();
            frontendData.put("MaterialId", newId);
            log.info("自动生成物料编号 MaterialId={}", newId);
        }

        Map<String, Object> xdmfDto = toXdmFFormat(frontendData);

        // Part/create 需要 master 和 branch 对象（空对象即可，xDM-F 会自动生成）
        xdmfDto.put("master", new HashMap<>());
        xdmfDto.put("branch", new HashMap<>());

        // 确保 stockQuantity_Unit 存在（Part/create 的必填字段）
        // 动态查询 xDM-F 中实际可用的 MeasuringUnit ID
        String unitId = getDefaultUnitId();
        if (unitId != null) {
            if (!xdmfDto.containsKey("stockQuantity_Unit")) {
                Map<String, Object> unitRef = new HashMap<>();
                unitRef.put("clazz", "MeasuringUnit");
                unitRef.put("id", unitId);
                xdmfDto.put("stockQuantity_Unit", unitRef);
            }
        } else {
            // 无法找到有效的 MeasuringUnit ID，移除字段避免发送无效 ID
            log.warn("无法获取有效的 MeasuringUnit ID，移除 stockQuantity_Unit 字段");
            xdmfDto.remove("stockQuantity_Unit");
        }

        Map<String, Object> result = xdmfClient.create(ENTITY, "create", xdmfDto);
        return toFrontendFormat(result);
    }

    /**
     * 获取默认量纲单位 ID（懒加载 + 缓存）
     * 从 xDM-F 查询 MeasuringUnit 实体，取第一个可用的量纲 ID
     */
    private String getDefaultUnitId() {
        if (cachedDefaultUnitId != null) return cachedDefaultUnitId;

        // === 方式1: 通过基础数据 API 查询 MeasuringUnit（系统实体） ===
        String[] basicOps = {"find", "list", "query"};
        for (String op : basicOps) {
            try {
                log.info("尝试基础 API 查询 MeasuringUnit/{} ...", op);
                List<Map<String, Object>> units = xdmfClient.queryBasic("MeasuringUnit", op);
                if (!units.isEmpty()) {
                    logUnitsAndCache(units);
                    return cachedDefaultUnitId;
                }
            } catch (Exception e) {
                log.warn("基础 API MeasuringUnit/{} 查询失败: {}", op, e.getMessage());
            }
        }

        // === 方式2: 通过动态 API 查询 MeasuringUnit ===
        for (String op : basicOps) {
            try {
                log.info("尝试动态 API 查询 MeasuringUnit/{} ...", op);
                List<Map<String, Object>> units = xdmfClient.query("MeasuringUnit", op, Collections.emptyList());
                if (!units.isEmpty()) {
                    logUnitsAndCache(units);
                    return cachedDefaultUnitId;
                }
            } catch (Exception e) {
                log.warn("动态 API MeasuringUnit/{} 查询失败: {}", op, e.getMessage());
            }
        }

        // === 方式3: 从已有 Part 数据中提取 MeasuringUnit ID ===
        try {
            log.info("尝试从已有 Part 数据中提取 MeasuringUnit ID...");
            List<Map<String, Object>> parts = xdmfClient.query(ENTITY, "find", Collections.emptyList());
            for (Map<String, Object> part : parts) {
                Object unitObj = part.get("stockQuantity_Unit");
                if (unitObj instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> unitMap = (Map<String, Object>) unitObj;
                    String id = String.valueOf(unitMap.get("id"));
                    if (id != null && !id.equals("null") && !id.isBlank()) {
                        cachedDefaultUnitId = id;
                        log.info("从已有 Part 数据中发现 MeasuringUnit: id={}, name={}", id, unitMap.get("name"));
                        return cachedDefaultUnitId;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("从已有 Part 数据提取 MeasuringUnit 失败: {}", e.getMessage());
        }

        log.error("无法从 xDM-F 发现任何 MeasuringUnit，将尝试不带 stockQuantity_Unit 创建物料");
        return null;
    }

    private void logUnitsAndCache(List<Map<String, Object>> units) {
        log.info("发现 {} 个量纲单位:", units.size());
        for (Map<String, Object> unit : units) {
            log.info("  量纲: id={}, name={}, businessCode={}, keys={}",
                    unit.get("id"), unit.get("name"),
                    unit.get("businessCode"), unit.keySet());
        }
        cachedDefaultUnitId = String.valueOf(units.get(0).get("id"));
        log.info("使用默认量纲 ID: {}", cachedDefaultUnitId);
    }

    /**
     * 更新物料
     * <p>
     * ⚠ Part 是版本化实体，更新流程：checkout → updateAndCheckin
     * 1. 查询 Part 获取 masterId
     * 2. checkout（检出，创建工作副本）
     * 3. updateAndCheckin（在工作副本上更新并检入）
     * 如果 updateAndCheckin 失败，自动 undoCheckout 撤销检出
     *
     * @param xdmfId xDM-F 内部 id
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> update(String xdmfId, Map<String, Object> frontendData) {
        // 1. 查询 Part 获取 masterId（版本化操作需要 masterId）
        List<Map<String, Object>> found = xdmfClient.query(ENTITY, "find",
                List.of(XdmFClient.eq("id", xdmfId)));
        if (found.isEmpty()) {
            throw new RuntimeException("物料不存在: xDM-F id=" + xdmfId);
        }
        Map<String, Object> part = found.get(0);
        String masterId = null;
        Object masterObj = part.get("master");
        if (masterObj instanceof Map) {
            masterId = String.valueOf(((Map<String, Object>) masterObj).get("id"));
        }
        if (masterId == null || "null".equals(masterId)) {
            throw new RuntimeException("物料更新失败: 无法获取 masterId");
        }
        log.info("物料更新 | xdmfId={} | masterId={}", xdmfId, masterId);

        // 2. 检出 checkout（创建工作副本）
        Map<String, Object> checkoutParams = new HashMap<>();
        checkoutParams.put("masterId", masterId);
        checkoutParams.put("modifier", "xdmAdmin");
        Map<String, Object> checkoutResp = xdmfClient.call(ENTITY, "checkout", checkoutParams);
        log.info("Part/checkout 响应: {}", checkoutResp);
        if (!"SUCCESS".equals(checkoutResp.get("result"))) {
            String errMsg = checkoutResp.get("error_msg") != null
                    ? String.valueOf(checkoutResp.get("error_msg"))
                    : String.valueOf(checkoutResp.get("errors"));
            log.error("物料检出失败 | masterId={} | error={}", masterId, errMsg);
            throw new RuntimeException("物料检出失败: " + errMsg);
        }

        // 3. 更新并检入 updateAndCheckin
        try {
            Map<String, Object> xdmfDto = toXdmFFormat(frontendData);

            Map<String, Object> updateCheckinParams = new HashMap<>();
            updateCheckinParams.put("masterId", masterId);
            updateCheckinParams.put("modifier", "xdmAdmin");
            updateCheckinParams.put("data", xdmfDto);

            Map<String, Object> response = xdmfClient.call(ENTITY, "updateAndCheckin", updateCheckinParams);
            log.info("Part/updateAndCheckin 响应: {}", response);

            Object result = response.get("result");
            if (!"SUCCESS".equals(result)) {
                String errMsg = response.get("error_msg") != null
                        ? String.valueOf(response.get("error_msg"))
                        : String.valueOf(response.get("errors"));
                log.error("物料更新并检入失败 | masterId={} | error={}", masterId, errMsg);
                throw new RuntimeException("物料更新失败: " + errMsg);
            }

            Object data = response.get("data");
            if (data instanceof Map) {
                return toFrontendFormat((Map<String, Object>) data);
            }
            if (data instanceof List && !((List<?>) data).isEmpty()) {
                return toFrontendFormat((Map<String, Object>) ((List<?>) data).get(0));
            }
            // 更新成功但无返回数据，通过 masterId 重新查询最新版本
            // 注意：不能用旧 xdmfId 查询，因为 updateAndCheckin 会创建新版本（新 id）
            List<Map<String, Object>> refound = xdmfClient.query(ENTITY, "find",
                    List.of(XdmFClient.eq("master.id", masterId)));
            refound = keepLatestVersions(refound);
            if (!refound.isEmpty()) {
                return toFrontendFormat(refound.get(0));
            }
            throw new RuntimeException("物料更新失败: 返回数据为空");
        } catch (Exception e) {
            // 更新失败时，撤销检出，避免对象一直处于检出锁定状态
            log.warn("物料更新异常，尝试撤销检出 | masterId={}", masterId);
            try {
                Map<String, Object> undoParams = new HashMap<>();
                undoParams.put("masterId", masterId);
                undoParams.put("modifier", "xdmAdmin");
                Map<String, Object> undoResp = xdmfClient.call(ENTITY, "undoCheckout", undoParams);
                log.info("Part/undoCheckout 响应: {}", undoResp);
            } catch (Exception undoEx) {
                log.warn("撤销检出失败: {}", undoEx.getMessage());
            }
            throw e;
        }
    }

    /**
     * 删除物料
     * xDM-F: POST Part/logicalDeleteLatestVersion
     * ⚠ logicalDeleteLatestVersion 需要 masterId（PartMaster 的 ID），而非 Part 的 id
     * ⚠ 前端要求级联删除关联的 BOM 记录，需在此方法中额外处理
     *
     * @param xdmfId xDM-F 内部 id (Part 的 id)
     */
    @SuppressWarnings("unchecked")
    public void delete(String xdmfId) {
        // 1. 先查询 Part 获取 masterId（logicalDeleteLatestVersion 需要 masterId）
        List<Map<String, Object>> found = xdmfClient.query(ENTITY, "find",
                List.of(XdmFClient.eq("id", xdmfId)));
        if (found.isEmpty()) {
            log.warn("物料不存在: xDM-F id={}", xdmfId);
            return; // 已不存在，视为删除成功
        }

        Map<String, Object> part = found.get(0);
        String masterId = null;
        Object masterObj = part.get("master");
        if (masterObj instanceof Map) {
            masterId = String.valueOf(((Map<String, Object>) masterObj).get("id"));
        }
        if (masterId == null || "null".equals(masterId)) {
            throw new RuntimeException("物料删除失败: 无法获取 masterId");
        }

        // 2. 先删除关联的 BOM 记录（通过 BomLinkService 处理）
        // 注意：此处需要注入 BomLinkService 做级联删除，或在 Controller 层协调

        // 3. 删除物料本身（logicalDeleteLatestVersion 需要 masterId + modifier）
        Map<String, Object> params = new HashMap<>();
        params.put("masterId", masterId);
        params.put("modifier", "xdmAdmin");
        Map<String, Object> response = xdmfClient.call(ENTITY, "logicalDeleteLatestVersion", params);
        log.info("Part/logicalDeleteLatestVersion 响应: {}", response);
        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            Object errorMsg = response.get("error_msg");
            Object errors = response.get("errors");
            throw new RuntimeException("物料删除失败: " + (errorMsg != null ? errorMsg : errors));
        }
        log.info("物料已删除: xDM-F id={}, masterId={}", xdmfId, masterId);
    }

    // ==================== 内部方法 ====================

    /**
     * xDM-F 响应 → 前端格式
     */
    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        // 使用 xDM-F 内部 id 作为前端主键
        fe.put("id", xdmf.get("id"));
        fe.put("MaterialId", xdmf.get("materialId"));
        fe.put("MaterialName", xdmf.get("materialName"));
        fe.put("specModel", xdmf.get("specModel"));
        fe.put("Supplier", xdmf.get("supplier"));
        fe.put("stockQuantity", xdmf.get("stockQuantity"));

        // stockQuantity_Unit 在 xDM-F 中是引用对象，需提取显示文本
        Object unit = xdmf.get("stockQuantity_Unit");
        if (unit instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> unitMap = (Map<String, Object>) unit;
            fe.put("stockQuantity_unit", unitMap.getOrDefault("name", "件"));
        } else {
            fe.put("stockQuantity_unit", unit != null ? unit.toString() : "件");
        }

        // category: xDM-F 无此字段，暂从 description 或自定义属性获取
        fe.put("category", xdmf.getOrDefault("category", ""));
        fe.put("version", xdmf.getOrDefault("version", "1.0"));
        fe.put("_xdmfId", xdmf.get("id"));
        // 保留 master id 用于版本查询
        if (xdmf.get("master") instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> master = (Map<String, Object>) xdmf.get("master");
            fe.put("_masterId", master.get("id"));
        }
        return fe;
    }

    /**
     * 前端格式 → xDM-F 请求格式
     */
    private Map<String, Object> toXdmFFormat(Map<String, Object> fe) {
        Map<String, Object> xdmf = new LinkedHashMap<>();
        // materialId: int64, 仅在非 null 时传入
        Object matId = fe.get("MaterialId");
        if (matId != null) {
            xdmf.put("materialId", toLong(matId));
        }
        if (fe.containsKey("MaterialName"))   xdmf.put("materialName", fe.get("MaterialName"));
        if (fe.containsKey("specModel"))      xdmf.put("specModel", fe.get("specModel"));
        if (fe.containsKey("Supplier"))       xdmf.put("supplier", fe.get("Supplier"));
        // stockQuantity: int64
        if (fe.containsKey("stockQuantity")) {
            xdmf.put("stockQuantity", toLong(fe.get("stockQuantity")));
        }

        // stockQuantity_Unit 需转为引用对象格式
        if (fe.containsKey("stockQuantity_unit")) {
            String unitName = String.valueOf(fe.get("stockQuantity_unit"));
            String unitId = resolveUnitId(unitName);
            if (unitId != null) {
                Map<String, Object> unitRef = new HashMap<>();
                unitRef.put("clazz", "MeasuringUnit");
                unitRef.put("id", unitId);
                xdmf.put("stockQuantity_Unit", unitRef);
            }
            // unitId 为 null 时不设置 stockQuantity_Unit，避免发送无效 ID
        }

        return xdmf;
    }

    /**
     * 将单位名称映射为 xDM-F 量纲 ID
     * 动态查询 xDM-F 中的可用量纲，不再硬编码
     */
    private String resolveUnitId(String unitName) {
        String id = getDefaultUnitId();
        return id; // 如果为 null, toXdmFFormat 中的调用方会处理
    }

    /**
     * 版本去重：按 masterId 分组，只保留最新版本。
     * <p>
     * Part 是版本化实体，每次 updateAndCheckin 会产生一个新版本（新 id）。
     * Part/find 返回所有版本，会导致更新后出现"重复"记录。
     * 此方法确保每个 masterId 只保留 latestVersion=true 或 iteration 最大的那条。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> keepLatestVersions(List<Map<String, Object>> items) {
        if (items == null || items.size() <= 1) return items;

        // 按 masterId 分组
        Map<String, Map<String, Object>> bestByMaster = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            String masterId = extractMasterId(item);
            Map<String, Object> existing = bestByMaster.get(masterId);
            if (existing == null) {
                bestByMaster.put(masterId, item);
            } else {
                // 比较：优先 latestVersion=true，其次 iteration 更大
                if (isNewerVersion(item, existing)) {
                    bestByMaster.put(masterId, item);
                }
            }
        }

        if (bestByMaster.size() < items.size()) {
            log.info("版本去重: {} 条记录 → {} 条（按 masterId 保留最新版本）",
                    items.size(), bestByMaster.size());
        }
        return new ArrayList<>(bestByMaster.values());
    }

    /**
     * 从 Part 数据中提取 masterId
     */
    @SuppressWarnings("unchecked")
    private String extractMasterId(Map<String, Object> item) {
        Object masterObj = item.get("master");
        if (masterObj instanceof Map) {
            Object id = ((Map<String, Object>) masterObj).get("id");
            if (id != null && !"null".equals(String.valueOf(id))) {
                return String.valueOf(id);
            }
        }
        // fallback: 用自身 id（不应发生）
        return "_no_master_" + item.get("id");
    }

    /**
     * 判断 candidate 是否比 current 更新
     * 优先看 latestVersion/latest 标记，其次看 iteration、rdmVersion
     */
    private boolean isNewerVersion(Map<String, Object> candidate, Map<String, Object> current) {
        boolean candidateLatest = Boolean.TRUE.equals(candidate.get("latestVersion"))
                || Boolean.TRUE.equals(candidate.get("latest"));
        boolean currentLatest = Boolean.TRUE.equals(current.get("latestVersion"))
                || Boolean.TRUE.equals(current.get("latest"));

        if (candidateLatest && !currentLatest) return true;
        if (!candidateLatest && currentLatest) return false;

        // 都标记了 latest 或都没标记，比较 iteration
        int candidateIter = toInt(candidate.get("iteration"));
        int currentIter = toInt(current.get("iteration"));
        if (candidateIter != currentIter) return candidateIter > currentIter;

        // iteration 相同，比较 rdmVersion
        int candidateVer = toInt(candidate.get("rdmVersion"));
        int currentVer = toInt(current.get("rdmVersion"));
        return candidateVer > currentVer;
    }

    /**
     * 安全转 int
     */
    private int toInt(Object val) {
        if (val instanceof Number) return ((Number) val).intValue();
        if (val != null) {
            try { return Integer.parseInt(String.valueOf(val)); }
            catch (NumberFormatException ignored) {}
        }
        return 0;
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
