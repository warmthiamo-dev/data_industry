package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 物料分类管理服务
 * <p>
 * Classfiy_part_new 在 xDM-F 中是「树形节点数据实体」（TreeNode），
 * 用于构建物料的层级分类树。
 * <p>
 * ⚠ 重要发现（来自 YAML 分析）:
 *   - find / query / getChildList 返回 QueryViewDTO，不含 name、parentNode 等字段
 *   - list 端点返回 ListViewDTO，包含 name、parentNode、fullPath、leafFlag、rootNode
 *   - get / batchGet 返回 ViewDTO，也包含完整字段
 *   - 因此查询列表必须使用 "list" 端点，不能用 "find" 或 "query"
 * <p>
 * 关键字段（ListViewDTO / ViewDTO）：
 *   name             → 分类名称（自定义业务属性）
 *   parentNode       → 父节点引用 {id, clazz}（为空则为根节点）
 *   fullPath         → 全路径（xDM-F 自动生成，用"/"分隔）
 *   leafFlag         → 是否叶子节点（自动维护）
 *   rootNode         → 根节点引用（自动维护）
 * <p>
 * 关系实体 Classfiy_Part_relation_new:
 *   source → Part（物料版本对象引用）
 *   target → Classfiy_part_new（分类节点引用）
 *   用于表达「物料属于某个分类」
 */
@Slf4j
@Service
public class ClassifyPartService {

    private final XdmFClient xdmfClient;

    private static final String ENTITY = "Classfiy_part_new";
    private static final String REL_ENTITY = "Classfiy_Part_relation_new";

    public ClassifyPartService(XdmFClient xdmfClient) {
        this.xdmfClient = xdmfClient;
    }

    // ==================== 分类 CRUD ====================

    /**
     * 查询所有分类，组装成前端需要的树形结构。
     * <p>
     * 必须使用 "list" 端点（返回 ListViewDTO，包含 name/parentNode/fullPath 等字段）。
     * "find" 和 "query" 返回 QueryViewDTO，不包含这些字段！
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> list() {
        // ===== 策略1: list 端点全量查询（返回 ListViewDTO，含全部字段） =====
        try {
            List<Map<String, Object>> xdmfList = xdmfClient.query(ENTITY, "list", Collections.emptyList());
            log.info("list 端点查询: 获取到 {} 条分类", xdmfList.size());
            if (!xdmfList.isEmpty()) {
                log.debug("list 第一条数据: {}", xdmfList.get(0));
                List<Map<String, Object>> flatList = xdmfList.stream()
                        .map(this::toFrontendFormat)
                        .collect(Collectors.toList());
                return buildTree(flatList);
            }
        } catch (Exception e) {
            log.warn("list 端点查询失败: {}", e.getMessage());
        }

        // ===== 策略2: count + batchGet（ViewDTO 也含完整字段） =====
        try {
            // 先用 count 检查是否有数据
            Map<String, Object> countParams = new HashMap<>();
            countParams.put("isNeedTotal", true);
            Map<String, Object> countResp = xdmfClient.call(ENTITY, "count", countParams);
            if ("SUCCESS".equals(countResp.get("result"))) {
                Object data = countResp.get("data");
                long total = 0;
                if (data instanceof Number) {
                    total = ((Number) data).longValue();
                } else if (data instanceof Map) {
                    Object totalRecord = ((Map<?, ?>) data).get("totalRecord");
                    if (totalRecord instanceof Number) total = ((Number) totalRecord).longValue();
                }
                log.info("count 返回总数: {}", total);

                if (total > 0) {
                    // 尝试 find 端点获取 ID 列表，然后 batchGet 获取完整数据
                    List<Map<String, Object>> findResult = xdmfClient.query(ENTITY, "find", Collections.emptyList());
                    if (!findResult.isEmpty()) {
                        // 提取 ID 列表
                        List<String> ids = findResult.stream()
                                .map(m -> String.valueOf(m.get("id")))
                                .filter(id -> !"null".equals(id))
                                .collect(Collectors.toList());
                        if (!ids.isEmpty()) {
                            // batchGet 获取完整 ViewDTO（含 name 等字段）
                            List<Map<String, Object>> fullRecords = batchGetByIds(ids);
                            if (!fullRecords.isEmpty()) {
                                log.info("策略2(find+batchGet): 获取到 {} 条完整分类数据", fullRecords.size());
                                List<Map<String, Object>> flatList = fullRecords.stream()
                                        .map(this::toFrontendFormat)
                                        .collect(Collectors.toList());
                                return buildTree(flatList);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("策略2(count+batchGet) 失败: {}", e.getMessage());
        }

        log.warn("所有查询策略均无结果");
        return Collections.emptyList();
    }

    /**
     * 查询所有分类（扁平列表，用于下拉选择）
     */
    public List<Map<String, Object>> flatList() {
        List<Map<String, Object>> tree = list();
        List<Map<String, Object>> flat = new ArrayList<>();
        flattenTree(tree, flat);
        return flat;
    }

    /**
     * 创建分类节点
     *
     * @param name     分类名称
     * @param parentId 父节点 xDM-F id（null 表示根节点）
     */
    public Map<String, Object> create(String name, String parentId) {
        // 清理 parentId — 前端可能传入 []、"null"、空字符串、空数组等无效值
        if (parentId != null) {
            parentId = parentId.trim();
            if (parentId.isEmpty() || "null".equals(parentId) || "[]".equals(parentId)) {
                parentId = null;
            }
        }

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("name", name);

        // 只有 parentId 有效时才设置 parentNode
        if (parentId != null && !parentId.isBlank()) {
            Map<String, Object> parentRef = new HashMap<>();
            parentRef.put("id", parentId);
            parentRef.put("clazz", ENTITY);
            dto.put("parentNode", parentRef);
        }
        // 根节点不传 parentNode 字段

        log.info("创建分类: name={}, parentId={}", name, parentId);
        Map<String, Object> result = xdmfClient.create(ENTITY, "create", dto);
        log.info("创建分类成功: result={}", result);
        return toFrontendFormat(result);
    }

    /**
     * 删除分类节点（使用 deleteNodeRecursively 级联删除节点及所有后代）
     */
    public void delete(String xdmfId) {
        // 1. 先删除该分类及后代的关联关系
        deleteRelationsCascade(xdmfId);

        // 2. 使用 deleteNodeRecursively 一次性删除节点及所有后代（dynamic API）
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("id", xdmfId);
            Map<String, Object> response = xdmfClient.call(ENTITY, "deleteNodeRecursively", params);
            Object result = response.get("result");
            if (!"SUCCESS".equals(result)) {
                log.warn("deleteNodeRecursively 失败，尝试 logicalDelete: result={}, errors={}",
                        result, response.get("errors"));
                xdmfClient.logicalDelete(ENTITY, "logicalDelete", xdmfId, null);
            }
            log.info("分类已删除(递归): xDM-F id={}", xdmfId);
        } catch (Exception e) {
            log.warn("deleteNodeRecursively 异常，尝试 logicalDelete: {}", e.getMessage());
            xdmfClient.logicalDelete(ENTITY, "logicalDelete", xdmfId, null);
            log.info("分类已删除(单节点): xDM-F id={}", xdmfId);
        }
    }

    // ==================== 分类-物料关系 ====================

    /**
     * 查询所有分类-物料关系
     * 返回: Map<partXdmfId, categoryXdmfId>
     */
    @SuppressWarnings("unchecked")
    public Map<String, String> listRelations() {
        List<Map<String, Object>> rels = xdmfClient.query(REL_ENTITY, "list", Collections.emptyList());
        Map<String, String> result = new HashMap<>();
        for (Map<String, Object> rel : rels) {
            Object source = rel.get("source");
            Object target = rel.get("target");
            if (source instanceof Map && target instanceof Map) {
                String partId = String.valueOf(((Map<?, ?>) source).get("id"));
                String catId = String.valueOf(((Map<?, ?>) target).get("id"));
                result.put(partId, catId);
            }
        }
        log.info("查询分类关系: 共 {} 条", result.size());
        return result;
    }

    /**
     * 查询所有关系记录（完整数据，包含关系 id）
     */
    public List<Map<String, Object>> listRelationsFull() {
        return xdmfClient.query(REL_ENTITY, "list", Collections.emptyList());
    }

    /**
     * 为物料设置分类（创建关系）
     */
    public void createRelation(String partXdmfId, String categoryId) {
        Map<String, Object> relDto = new LinkedHashMap<>();
        relDto.put("source", Map.of("id", partXdmfId, "clazz", "Part"));
        relDto.put("target", Map.of("id", categoryId, "clazz", ENTITY));
        relDto.put("name", "part_category_link");
        try {
            xdmfClient.create(REL_ENTITY, "create", relDto);
            log.info("创建物料-分类关系: partId={}, categoryId={}", partXdmfId, categoryId);
        } catch (Exception e) {
            log.warn("创建物料-分类关系失败: partId={}, categoryId={}, error={}", partXdmfId, categoryId, e.getMessage());
        }
    }

    /**
     * 删除物料的分类关系
     */
    @SuppressWarnings("unchecked")
    public void deleteRelationByPart(String partXdmfId) {
        try {
            List<Map<String, Object>> conditions = List.of(
                    XdmFClient.eq("source.id", partXdmfId)
            );
            List<Map<String, Object>> rels = xdmfClient.query(REL_ENTITY, "list", conditions);
            for (Map<String, Object> rel : rels) {
                String relId = String.valueOf(rel.get("id"));
                if (!"null".equals(relId)) {
                    try {
                        xdmfClient.logicalDelete(REL_ENTITY, "delete", relId, null);
                    } catch (Exception e) {
                        log.warn("删除物料-分类关系失败: relId={}, error={}", relId, e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("查询物料-分类关系失败: {}", e.getMessage());
        }
    }

    // ==================== 辅助查询方法 ====================

    /**
     * 通过 batchGet 获取完整的分类数据（ViewDTO 包含 name 等全部字段）
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> batchGetByIds(List<String> ids) {
        try {
            List<Map<String, Object>> idParams = ids.stream()
                    .map(id -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("id", id);
                        return m;
                    })
                    .collect(Collectors.toList());

            Map<String, Object> response = xdmfClient.call(ENTITY, "batchGet", idParams);
            Object result = response.get("result");
            if ("SUCCESS".equals(result)) {
                Object data = response.get("data");
                if (data instanceof List) {
                    return (List<Map<String, Object>>) data;
                }
            }
            log.warn("batchGet 失败: result={}, errors={}", result, response.get("errors"));
        } catch (Exception e) {
            log.warn("batchGet 异常: {}", e.getMessage());
        }
        return Collections.emptyList();
    }

    // ==================== 级联关系删除 ====================

    /**
     * 删除分类及其所有后代的关联关系
     */
    private void deleteRelationsCascade(String xdmfId) {
        // 删除当前节点的关系
        deleteRelationsByCategory(xdmfId);

        // 尝试通过 list 获取所有分类，找出后代节点
        try {
            List<Map<String, Object>> allCategories = xdmfClient.query(ENTITY, "list", Collections.emptyList());
            Set<String> descendantIds = new HashSet<>();
            collectDescendantIds(allCategories, xdmfId, descendantIds);
            for (String descId : descendantIds) {
                deleteRelationsByCategory(descId);
            }
        } catch (Exception e) {
            log.warn("级联删除后代关系失败: {}", e.getMessage());
        }
    }

    /**
     * 从扁平列表中收集指定节点的所有后代 ID
     */
    @SuppressWarnings("unchecked")
    private void collectDescendantIds(List<Map<String, Object>> allNodes, String parentId, Set<String> result) {
        for (Map<String, Object> node : allNodes) {
            Object parentNode = node.get("parentNode");
            if (parentNode instanceof Map) {
                String pid = String.valueOf(((Map<?, ?>) parentNode).get("id"));
                if (parentId.equals(pid)) {
                    String nodeId = String.valueOf(node.get("id"));
                    if (result.add(nodeId)) {
                        // 递归收集子孙
                        collectDescendantIds(allNodes, nodeId, result);
                    }
                }
            }
        }
    }

    /**
     * 删除某分类下的所有关系
     */
    @SuppressWarnings("unchecked")
    private void deleteRelationsByCategory(String categoryId) {
        try {
            List<Map<String, Object>> conditions = List.of(
                    XdmFClient.eq("target.id", categoryId)
            );
            List<Map<String, Object>> rels = xdmfClient.query(REL_ENTITY, "list", conditions);
            for (Map<String, Object> rel : rels) {
                String relId = String.valueOf(rel.get("id"));
                if (!"null".equals(relId)) {
                    try {
                        xdmfClient.logicalDelete(REL_ENTITY, "delete", relId, null);
                    } catch (Exception e) {
                        log.warn("删除分类关系失败: relId={}, error={}", relId, e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("查询分类关系失败: {}", e.getMessage());
        }
    }

    // ==================== 工具方法 ====================

    /**
     * xDM-F → 前端格式
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        fe.put("id", xdmf.get("id"));
        fe.put("name", xdmf.get("name"));
        fe.put("fullPath", xdmf.getOrDefault("fullPath", ""));
        fe.put("rawFullPath", xdmf.getOrDefault("rawFullPath", ""));
        fe.put("leafFlag", xdmf.getOrDefault("leafFlag", true));

        Object parentNode = xdmf.get("parentNode");
        if (parentNode instanceof Map) {
            fe.put("parentId", ((Map<?, ?>) parentNode).get("id"));
        } else {
            fe.put("parentId", null);
        }

        return fe;
    }

    /**
     * 将树形结构拉平为列表
     */
    @SuppressWarnings("unchecked")
    private void flattenTree(List<Map<String, Object>> tree, List<Map<String, Object>> flat) {
        for (Map<String, Object> node : tree) {
            flat.add(node);
            Object children = node.get("children");
            if (children instanceof List) {
                flattenTree((List<Map<String, Object>>) children, flat);
            }
        }
    }

    /**
     * 将扁平列表组装成树形结构
     */
    private List<Map<String, Object>> buildTree(List<Map<String, Object>> flatList) {
        Map<String, Map<String, Object>> idMap = new LinkedHashMap<>();
        for (Map<String, Object> node : flatList) {
            String id = String.valueOf(node.get("id"));
            node.put("children", new ArrayList<>());
            idMap.put(id, node);
        }

        List<Map<String, Object>> roots = new ArrayList<>();

        for (Map<String, Object> node : flatList) {
            Object parentId = node.get("parentId");
            if (parentId == null || "null".equals(String.valueOf(parentId))) {
                roots.add(node);
            } else {
                Map<String, Object> parent = idMap.get(String.valueOf(parentId));
                if (parent != null) {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> children = (List<Map<String, Object>>) parent.get("children");
                    children.add(node);
                } else {
                    roots.add(node);
                }
            }
        }

        return roots;
    }
}
