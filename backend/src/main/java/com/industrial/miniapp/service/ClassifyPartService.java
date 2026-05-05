package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.ClassifyPartEntity;
import com.industrial.miniapp.entity.ClassifyPartRelationEntity;
import com.industrial.miniapp.repository.ClassifyPartRepository;
import com.industrial.miniapp.repository.ClassifyPartRelationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ClassifyPartService {

    private final ClassifyPartRepository classifyPartRepository;
    private final ClassifyPartRelationRepository relationRepository;

    public ClassifyPartService(ClassifyPartRepository classifyPartRepository,
                                ClassifyPartRelationRepository relationRepository) {
        this.classifyPartRepository = classifyPartRepository;
        this.relationRepository = relationRepository;
    }

    // ==================== 分类 CRUD ====================

    public List<Map<String, Object>> list() {
        List<ClassifyPartEntity> entities = classifyPartRepository.findAll();
        List<Map<String, Object>> flatList = entities.stream()
                .map(this::toMap)
                .collect(Collectors.toList());
        return buildTree(flatList);
    }

    public List<Map<String, Object>> flatList() {
        List<Map<String, Object>> tree = list();
        List<Map<String, Object>> flat = new ArrayList<>();
        flattenTree(tree, flat);
        return flat;
    }

    @Transactional
    public Map<String, Object> create(String name, String parentId) {
        if (parentId != null) {
            parentId = parentId.trim();
            if (parentId.isEmpty() || "null".equals(parentId) || "[]".equals(parentId)) {
                parentId = null;
            }
        }

        ClassifyPartEntity entity = new ClassifyPartEntity();
        entity.setName(name);
        if (parentId != null && !parentId.isBlank()) {
            entity.setParentId(Long.parseLong(parentId));
        }

        // 构建 fullPath
        if (entity.getParentId() != null) {
            ClassifyPartEntity parent = classifyPartRepository.findById(entity.getParentId()).orElse(null);
            if (parent != null) {
                entity.setFullPath(parent.getFullPath() + "/" + name);
            } else {
                entity.setFullPath(name);
            }
        } else {
            entity.setFullPath(name);
        }

        entity.setLeafFlag(true);
        entity = classifyPartRepository.save(entity);

        // 如果有父节点，更新父节点的 leafFlag
        if (entity.getParentId() != null) {
            ClassifyPartEntity parent = classifyPartRepository.findById(entity.getParentId()).orElse(null);
            if (parent != null) {
                parent.setLeafFlag(false);
                classifyPartRepository.save(parent);
            }
        }

        log.info("创建分类成功: id={}, name={}, parentId={}", entity.getId(), name, parentId);
        return toMap(entity);
    }

    @Transactional
    public void delete(String id) {
        Long entityId = Long.parseLong(id);

        // 收集所有后代 ID
        Set<Long> descendantIds = new HashSet<>();
        collectDescendantIds(entityId, descendantIds);

        // 删除所有后代的分类关系
        for (Long descId : descendantIds) {
            relationRepository.deleteByCategoryId(descId);
        }
        // 删除自身的分类关系
        relationRepository.deleteByCategoryId(entityId);

        // 删除所有后代节点
        for (Long descId : descendantIds) {
            classifyPartRepository.deleteById(descId);
        }
        // 删除自身
        classifyPartRepository.deleteById(entityId);

        log.info("分类已删除(递归): id={}, 后代数={}", id, descendantIds.size());
    }

    private void collectDescendantIds(Long parentId, Set<Long> result) {
        List<ClassifyPartEntity> children = classifyPartRepository.findByParentId(parentId);
        for (ClassifyPartEntity child : children) {
            if (result.add(child.getId())) {
                collectDescendantIds(child.getId(), result);
            }
        }
    }

    // ==================== 分类-物料关系 ====================

    public Map<String, String> listRelations() {
        List<ClassifyPartRelationEntity> rels = relationRepository.findAll();
        Map<String, String> result = new HashMap<>();
        for (ClassifyPartRelationEntity rel : rels) {
            result.put(String.valueOf(rel.getPartId()), String.valueOf(rel.getCategoryId()));
        }
        log.info("查询分类关系: 共 {} 条", result.size());
        return result;
    }

    public List<Map<String, Object>> listRelationsFull() {
        return relationRepository.findAll().stream()
                .map(rel -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rel.getId());
                    m.put("partId", rel.getPartId());
                    m.put("categoryId", rel.getCategoryId());
                    return m;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void createRelation(String partId, String categoryId) {
        ClassifyPartRelationEntity rel = new ClassifyPartRelationEntity();
        rel.setPartId(Long.parseLong(partId));
        rel.setCategoryId(Long.parseLong(categoryId));
        relationRepository.save(rel);
        log.info("创建物料-分类关系: partId={}, categoryId={}", partId, categoryId);
    }

    @Transactional
    public void deleteRelationByPart(String partId) {
        relationRepository.deleteByPartId(Long.parseLong(partId));
    }

    // ==================== 工具方法 ====================

    private Map<String, Object> toMap(ClassifyPartEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("name", e.getName());
        m.put("fullPath", e.getFullPath() != null ? e.getFullPath() : "");
        m.put("rawFullPath", e.getFullPath() != null ? e.getFullPath() : "");
        m.put("leafFlag", e.getLeafFlag() != null ? e.getLeafFlag() : true);
        m.put("parentId", e.getParentId());
        return m;
    }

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

    private List<Map<String, Object>> buildTree(List<Map<String, Object>> flatList) {
        Map<Object, Map<String, Object>> idMap = new LinkedHashMap<>();
        for (Map<String, Object> item : flatList) {
            idMap.put(item.get("id"), item);
            item.put("children", new ArrayList<>());
        }

        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> item : flatList) {
            Object parentId = item.get("parentId");
            if (parentId != null && idMap.containsKey(parentId)) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> siblings = (List<Map<String, Object>>) idMap.get(parentId).get("children");
                siblings.add(item);
            } else {
                roots.add(item);
            }
        }
        return roots;
    }
}
