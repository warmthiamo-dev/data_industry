package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.ClassifyPartService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 物料分类管理控制器
 * 前端 REST API → Spring Boot → xDM-F Classfiy_part (树形节点实体) + Classfiy_Part_relation (关系实体)
 */
@Slf4j
@RestController
@RequestMapping("/api/categories")
public class ClassifyPartController {

    private final ClassifyPartService classifyPartService;

    public ClassifyPartController(ClassifyPartService classifyPartService) {
        this.classifyPartService = classifyPartService;
    }

    /**
     * GET /api/categories
     * 获取分类树
     */
    @GetMapping
    public R<List<Map<String, Object>>> tree() {
        return R.ok(classifyPartService.list());
    }

    /**
     * GET /api/categories/flat
     * 获取扁平分类列表（用于下拉选择）
     */
    @GetMapping("/flat")
    public R<List<Map<String, Object>>> flat() {
        return R.ok(classifyPartService.flatList());
    }

    /**
     * POST /api/categories
     * 创建分类节点
     * body: { name: "分类名", parentId: "父节点id"(可选) }
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        String name = String.valueOf(data.get("name"));
        Object rawParentId = data.get("parentId");
        String parentId = null;
        if (rawParentId != null) {
            // 过滤掉空数组、"null"、"[]" 等无效值
            if (rawParentId instanceof java.util.Collection && ((java.util.Collection<?>) rawParentId).isEmpty()) {
                parentId = null;
            } else {
                String s = String.valueOf(rawParentId).trim();
                if (!s.isEmpty() && !"null".equals(s) && !"[]".equals(s)) {
                    parentId = s;
                }
            }
        }
        return R.ok("分类创建成功", classifyPartService.create(name, parentId));
    }

    /**
     * DELETE /api/categories/{id}
     * 删除分类节点（含子节点和关联关系）
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        classifyPartService.delete(id);
        return R.ok("分类已删除", null);
    }

    // ==================== 物料-分类关系 ====================

    /**
     * GET /api/categories/relations
     * 获取物料-分类映射 Map<partId, categoryId>
     */
    @GetMapping("/relations")
    public R<Map<String, String>> relations() {
        return R.ok(classifyPartService.listRelations());
    }

    /**
     * POST /api/categories/link
     * 设置物料分类（先删旧关系，再建新关系）
     * body: { partId: "物料xDM-F id", categoryId: "分类id" }
     */
    @PostMapping("/link")
    public R<Void> link(@RequestBody Map<String, Object> data) {
        String partId = String.valueOf(data.get("partId"));
        String categoryId = String.valueOf(data.get("categoryId"));

        // 先删除旧关系
        classifyPartService.deleteRelationByPart(partId);
        // 创建新关系
        classifyPartService.createRelation(partId, categoryId);
        return R.ok("分类设置成功", null);
    }

    /**
     * DELETE /api/categories/link/{partId}
     * 取消物料分类
     */
    @DeleteMapping("/link/{partId}")
    public R<Void> unlink(@PathVariable String partId) {
        classifyPartService.deleteRelationByPart(partId);
        return R.ok("分类关系已删除", null);
    }
}
