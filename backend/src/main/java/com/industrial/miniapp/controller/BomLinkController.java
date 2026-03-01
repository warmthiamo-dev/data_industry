package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.BomLinkService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * BOM 关系管理控制器
 * 前端 REST API → Spring Boot → xDM-F PartBOMlink (关系实体)
 */
@Slf4j
@RestController
@RequestMapping("/api/bom-links")
public class BomLinkController {

    private final BomLinkService bomLinkService;

    public BomLinkController(BomLinkService bomLinkService) {
        this.bomLinkService = bomLinkService;
    }

    /**
     * GET /api/bom-links
     * xDM-F: POST PartBOMlink/select
     */
    @GetMapping
    public R<List<Map<String, Object>>> list() {
        return R.ok(bomLinkService.list());
    }

    /**
     * POST /api/bom-links
     * xDM-F: POST PartBOMlink/create
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("BOM关系创建成功", bomLinkService.create(data));
    }

    /**
     * DELETE /api/bom-links/{id}
     * xDM-F: POST PartBOMlink/delete
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        bomLinkService.delete(id);
        return R.ok("BOM关系删除成功", null);
    }
}
