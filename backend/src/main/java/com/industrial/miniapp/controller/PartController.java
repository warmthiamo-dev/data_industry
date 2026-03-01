package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.PartService;
import com.industrial.miniapp.service.BomLinkService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 物料管理控制器
 * 前端 REST API → Spring Boot → xDM-F Part (版本化实体)
 */
@Slf4j
@RestController
@RequestMapping("/api/parts")
public class PartController {

    private final PartService partService;
    private final BomLinkService bomLinkService;

    public PartController(PartService partService, BomLinkService bomLinkService) {
        this.partService = partService;
        this.bomLinkService = bomLinkService;
    }

    /**
     * GET /api/parts?keyword=xxx
     * xDM-F: POST Part/getVersionByMaster
     */
    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(partService.list(keyword));
    }

    /**
     * POST /api/parts
     * xDM-F: POST Part/checkin
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("物料创建成功", partService.create(data));
    }

    /**
     * PUT /api/parts/{id}
     * xDM-F: POST Part/update
     */
    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("物料更新成功", partService.update(id, data));
    }

    /**
     * DELETE /api/parts/{id}
     * xDM-F: POST Part/logicalDeleteLatestVersion
     * ⚠ 级联删除关联的 BOM 记录
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        partService.delete(id);
        return R.ok("物料删除成功（含级联删除BOM）", null);
    }
}
