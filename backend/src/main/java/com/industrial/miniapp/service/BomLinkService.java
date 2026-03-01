package com.industrial.miniapp.service;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * BOM 关系管理服务
 * <p>
 * PartBOMlink 在 xDM-F 中是「关系实体」，连接两个 Part 对象（父件/子件）。
 * <p>
 * 前端字段 → xDM-F 字段映射:
 *   id               → id               (xDM-F 内部 ID)
 *   parent_part_id   → parent_Part_Id    (ObjectReferenceParamDTO 引用)
 *   child_part_id    → child_Part_Id     (ObjectReferenceParamDTO 引用)
 *   version          → version           (数字)
 *
 * xDM-F 额外字段:
 *   source  → 父件的 Part 版本对象引用
 *   target  → 子件的 PartMaster 对象引用
 * <p>
 * xDM-F 端点对应:
 *   查询 BOM    → POST PartBOMlink/select
 *   创建 BOM    → POST PartBOMlink/create 或 PartBOMlink/batchCreate
 *   删除 BOM    → POST PartBOMlink/delete
 *   批量删除    → POST PartBOMlink/batchDelete
 */
@Slf4j
@Service
public class BomLinkService {

    private final XdmFClient xdmfClient;

    private static final String ENTITY = "PartBOMlink";

    public BomLinkService(XdmFClient xdmfClient) {
        this.xdmfClient = xdmfClient;
    }

    /**
     * 查询全部 BOM 关系
     * xDM-F: POST PartBOMlink/list
     */
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> xdmfList = xdmfClient.query(ENTITY, "list", Collections.emptyList());

        return xdmfList.stream()
                .map(this::toFrontendFormat)
                .collect(Collectors.toList());
    }

    /**
     * 创建 BOM 关系
     * xDM-F: POST PartBOMlink/create
     *
     * @param parentPartXdmfId 父件的 xDM-F Part 版本 id
     * @param childPartXdmfId  子件的 xDM-F Part 版本 id
     * @param childMasterId    子件的 PartMaster id（关系 target）
     * @param version          BOM 版本号
     */
    public Map<String, Object> create(Map<String, Object> frontendData) {
        Map<String, Object> xdmfDto = new LinkedHashMap<>();

        // 构建 source（父件 Part 版本引用）和 target（子件 PartMaster 引用）
        Object parentId = frontendData.get("parent_part_id");
        Object childId = frontendData.get("child_part_id");
        Object childMasterId = frontendData.get("child_master_id");

        // source 引用父件的 Part 版本对象
        Map<String, Object> sourceRef = new HashMap<>();
        sourceRef.put("id", String.valueOf(parentId));
        sourceRef.put("clazz", "Part");
        xdmfDto.put("source", sourceRef);

        // target 引用子件的 PartMaster 对象
        Map<String, Object> targetRef = new HashMap<>();
        targetRef.put("id", String.valueOf(childMasterId != null ? childMasterId : childId));
        targetRef.put("clazz", "PartMaster");
        xdmfDto.put("target", targetRef);

        // parent_Part_Id 是 PartBOMlink 的必填字段（引用父件 Part）
        Map<String, Object> parentPartRef = new HashMap<>();
        parentPartRef.put("id", String.valueOf(parentId));
        parentPartRef.put("clazz", "Part");
        xdmfDto.put("parent_Part_Id", parentPartRef);

        // child_Part_Id 引用子件 Part
        Map<String, Object> childPartRef = new HashMap<>();
        childPartRef.put("id", String.valueOf(childId));
        childPartRef.put("clazz", "Part");
        xdmfDto.put("child_Part_Id", childPartRef);

        if (frontendData.containsKey("version")) {
            xdmfDto.put("version", frontendData.get("version"));
        }

        log.info("BOM创建请求: source={}, target={}", sourceRef, targetRef);
        Map<String, Object> result = xdmfClient.create(ENTITY, "create", xdmfDto);
        return toFrontendFormat(result);
    }

    /**
     * 删除 BOM 关系
     * xDM-F: POST PartBOMlink/delete
     */
    public void delete(String bomLinkId) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", bomLinkId);
        params.put("modifier", "system");

        Map<String, Object> response = xdmfClient.call(ENTITY, "delete", params);
        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            throw new RuntimeException("BOM 关系删除失败: " + response.get("errors"));
        }
    }

    /**
     * 根据父件 MaterialId 删除所有关联 BOM（级联删除用）
     */
    public void deleteByPartId(String partXdmfId) {
        // 查询所有与该 Part 相关的 BOM 关系
        List<Map<String, Object>> allLinks = list();
        List<String> toDelete = allLinks.stream()
                .filter(link -> {
                    Object parent = link.get("parent_part_id");
                    Object child = link.get("child_part_id");
                    return partXdmfId.equals(String.valueOf(parent))
                            || partXdmfId.equals(String.valueOf(child));
                })
                .map(link -> String.valueOf(link.get("_xdmfId")))
                .filter(id -> !"null".equals(id))
                .collect(Collectors.toList());

        if (!toDelete.isEmpty()) {
            xdmfClient.batchLogicalDelete(ENTITY, "batchDelete", toDelete, "system");
            log.info("级联删除 BOM 关系 {} 条", toDelete.size());
        }
    }

    // ==================== 内部方法 ====================

    private Map<String, Object> buildPartRef(Object partId) {
        Map<String, Object> ref = new HashMap<>();
        ref.put("id", String.valueOf(partId));
        ref.put("clazz", "Part");
        return ref;
    }

    private Map<String, Object> toFrontendFormat(Map<String, Object> xdmf) {
        Map<String, Object> fe = new LinkedHashMap<>();
        fe.put("id", extractIdFromRef(xdmf, "id"));

        // 从引用对象中提取 Part id
        fe.put("parent_part_id", extractIdFromRef(xdmf, "parent_Part_Id"));
        fe.put("child_part_id", extractIdFromRef(xdmf, "child_Part_Id"));
        fe.put("version", xdmf.getOrDefault("version", 1.0));
        fe.put("_xdmfId", xdmf.get("id"));
        return fe;
    }

    @SuppressWarnings("unchecked")
    private Object extractIdFromRef(Map<String, Object> xdmf, String field) {
        Object val = xdmf.get(field);
        if (val instanceof Map) {
            Map<String, Object> ref = (Map<String, Object>) val;
            return ref.getOrDefault("id", ref.getOrDefault("materialId", val));
        }
        return val;
    }
}
