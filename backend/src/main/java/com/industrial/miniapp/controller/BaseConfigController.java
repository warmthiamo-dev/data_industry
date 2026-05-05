package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.BaseConfigService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/base-config")
public class BaseConfigController {

    private final BaseConfigService baseConfigService;

    public BaseConfigController(BaseConfigService baseConfigService) {
        this.baseConfigService = baseConfigService;
    }

    // ==================== Currency ====================
    @GetMapping("/currencies")
    public R<List<Map<String, Object>>> listCurrencies(@RequestParam(required = false) String keyword) {
        return R.ok(baseConfigService.listCurrencies(keyword));
    }

    @PostMapping("/currencies")
    public R<Map<String, Object>> createCurrency(@RequestBody Map<String, Object> data) {
        return R.ok("货币创建成功", baseConfigService.createCurrency(data));
    }

    @PutMapping("/currencies/{id}")
    public R<Map<String, Object>> updateCurrency(@PathVariable Long id, @RequestBody Map<String, Object> data) {
        return R.ok("货币更新成功", baseConfigService.updateCurrency(id, data));
    }

    @DeleteMapping("/currencies/{id}")
    public R<Void> deleteCurrency(@PathVariable Long id) {
        baseConfigService.deleteCurrency(id);
        return R.ok("货币删除成功", null);
    }

    // ==================== Unit ====================
    @GetMapping("/units")
    public R<List<Map<String, Object>>> listUnits(@RequestParam(required = false) String keyword) {
        return R.ok(baseConfigService.listUnits(keyword));
    }

    @PostMapping("/units")
    public R<Map<String, Object>> createUnit(@RequestBody Map<String, Object> data) {
        return R.ok("单位创建成功", baseConfigService.createUnit(data));
    }

    @PutMapping("/units/{id}")
    public R<Map<String, Object>> updateUnit(@PathVariable Long id, @RequestBody Map<String, Object> data) {
        return R.ok("单位更新成功", baseConfigService.updateUnit(id, data));
    }

    @DeleteMapping("/units/{id}")
    public R<Void> deleteUnit(@PathVariable Long id) {
        baseConfigService.deleteUnit(id);
        return R.ok("单位删除成功", null);
    }

    // ==================== Region ====================
    @GetMapping("/regions")
    public R<List<Map<String, Object>>> listRegions(@RequestParam(required = false) String keyword) {
        return R.ok(baseConfigService.listRegions(keyword));
    }

    @PostMapping("/regions")
    public R<Map<String, Object>> createRegion(@RequestBody Map<String, Object> data) {
        return R.ok("区域创建成功", baseConfigService.createRegion(data));
    }

    @PutMapping("/regions/{id}")
    public R<Map<String, Object>> updateRegion(@PathVariable Long id, @RequestBody Map<String, Object> data) {
        return R.ok("区域更新成功", baseConfigService.updateRegion(id, data));
    }

    @DeleteMapping("/regions/{id}")
    public R<Void> deleteRegion(@PathVariable Long id) {
        baseConfigService.deleteRegion(id);
        return R.ok("区域删除成功", null);
    }

    // ==================== MaterialType ====================
    @GetMapping("/material-types")
    public R<List<Map<String, Object>>> listMaterialTypes(@RequestParam(required = false) String keyword) {
        return R.ok(baseConfigService.listMaterialTypes(keyword));
    }

    @PostMapping("/material-types")
    public R<Map<String, Object>> createMaterialType(@RequestBody Map<String, Object> data) {
        return R.ok("物料类型创建成功", baseConfigService.createMaterialType(data));
    }

    @PutMapping("/material-types/{id}")
    public R<Map<String, Object>> updateMaterialType(@PathVariable Long id, @RequestBody Map<String, Object> data) {
        return R.ok("物料类型更新成功", baseConfigService.updateMaterialType(id, data));
    }

    @DeleteMapping("/material-types/{id}")
    public R<Void> deleteMaterialType(@PathVariable Long id) {
        baseConfigService.deleteMaterialType(id);
        return R.ok("物料类型删除成功", null);
    }
}
