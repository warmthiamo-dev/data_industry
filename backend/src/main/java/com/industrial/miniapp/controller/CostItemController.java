package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.CostItemService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/cost-items")
public class CostItemController {

    private final CostItemService costItemService;

    public CostItemController(CostItemService costItemService) {
        this.costItemService = costItemService;
    }

    @GetMapping
    public R<List<Map<String, Object>>> list() {
        return R.ok(costItemService.list());
    }

    @GetMapping("/part/{partId}")
    public R<Map<String, Object>> getByPartId(@PathVariable Long partId) {
        Map<String, Object> result = costItemService.getByPartId(partId);
        return R.ok(result);
    }

    @PostMapping
    public R<Map<String, Object>> createOrUpdate(@RequestBody Map<String, Object> data) {
        return R.ok("成本项保存成功", costItemService.createOrUpdate(data));
    }

    @PostMapping("/calculate/{partId}")
    public R<Map<String, Object>> calculate(@PathVariable Long partId) {
        return R.ok("成本计算完成", costItemService.calculate(partId));
    }

    @DeleteMapping("/part/{partId}")
    public R<Void> deleteByPartId(@PathVariable Long partId) {
        costItemService.deleteByPartId(partId);
        return R.ok("成本项删除成功", null);
    }
}
