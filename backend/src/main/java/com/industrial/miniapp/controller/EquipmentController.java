package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.EquipmentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 设备管理控制器
 * 前端 REST API → Spring Boot → xDM-F Equipment
 */
@Slf4j
@RestController
@RequestMapping("/api/equipments")
public class EquipmentController {

    private final EquipmentService equipmentService;

    public EquipmentController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    /**
     * GET /api/equipments?keyword=xxx
     * xDM-F: POST Equipment/query
     */
    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(equipmentService.list(keyword));
    }

    /**
     * POST /api/equipments
     * xDM-F: POST Equipment/create
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("设备创建成功", equipmentService.create(data));
    }

    /**
     * PUT /api/equipments/{id}
     * xDM-F: POST Equipment/update
     */
    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("设备更新成功", equipmentService.update(id, data));
    }

    /**
     * DELETE /api/equipments/{id}
     * xDM-F: POST Equipment/logicalDelete
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        equipmentService.delete(id);
        return R.ok("设备删除成功", null);
    }
}
