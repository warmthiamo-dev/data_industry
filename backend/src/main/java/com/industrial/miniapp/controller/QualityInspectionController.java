package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.QualityInspectionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/inspections")
public class QualityInspectionController {

    private final QualityInspectionService inspectionService;

    public QualityInspectionController(QualityInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(inspectionService.list(keyword));
    }

    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("检测记录创建成功", inspectionService.create(data));
    }

    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("检测记录更新成功", inspectionService.update(id, data));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        inspectionService.delete(id);
        return R.ok("检测记录删除成功", null);
    }
}
