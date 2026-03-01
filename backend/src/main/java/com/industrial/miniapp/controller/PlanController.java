package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.PlanService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 工艺路线管理控制器
 * 前端 REST API → Spring Boot → xDM-F WorkingPlan + WorkingPlan_Procedure
 */
@Slf4j
@RestController
@RequestMapping("/api/plans")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    /**
     * GET /api/plans?keyword=xxx
     * xDM-F: POST WorkingPlan/count + WorkingPlan_Procedure/list
     */
    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(planService.list(keyword));
    }

    /**
     * POST /api/plans
     * xDM-F: POST WorkingPlan/batchUpdate + WorkingPlan_Procedure/save
     */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("工艺路线创建成功", planService.create(data));
    }

    /**
     * PUT /api/plans/{id}
     * xDM-F: POST WorkingPlan/updateByCondition + 关系重建
     */
    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("工艺路线更新成功", planService.update(id, data));
    }

    /**
     * DELETE /api/plans/{id}
     * xDM-F: POST WorkingPlan/batchLogicalDelete + 级联删除关系
     */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        planService.delete(id);
        return R.ok("工艺路线删除成功", null);
    }
}
