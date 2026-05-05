package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.MaintenanceRecordService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceRecordController {

    private final MaintenanceRecordService maintenanceService;

    public MaintenanceRecordController(MaintenanceRecordService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(maintenanceService.list(keyword));
    }

    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("维保记录创建成功", maintenanceService.create(data));
    }

    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("维保记录更新成功", maintenanceService.update(id, data));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        maintenanceService.delete(id);
        return R.ok("维保记录删除成功", null);
    }
}
