package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.ProcedureService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 工序管理控制器
 * 前端 REST API → Spring Boot → xDM-F WorkingProcedure
 */
@Slf4j
@RestController
@RequestMapping("/api/procedures")
public class ProcedureController {

    private final ProcedureService procedureService;

    public ProcedureController(ProcedureService procedureService) {
        this.procedureService = procedureService;
    }

    /**
     * GET /api/procedures?keyword=xxx
     * xDM-F: POST WorkingProcedure/statics
     */
    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(procedureService.list(keyword));
    }

    /**
     * POST /api/procedures
     * xDM-F: POST WorkingProcedure/create
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("工序创建成功", procedureService.create(data));
    }

    /**
     * PUT /api/procedures/{id}
     * xDM-F: POST WorkingProcedure/update
     */
    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("工序更新成功", procedureService.update(id, data));
    }

    /**
     * DELETE /api/procedures/{id}
     * xDM-F: POST WorkingProcedure/delete
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        procedureService.delete(id);
        return R.ok("工序删除成功", null);
    }
}
