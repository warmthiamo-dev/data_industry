package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.service.StockRecordService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/stock")
public class StockRecordController {

    private final StockRecordService stockService;

    public StockRecordController(StockRecordService stockService) {
        this.stockService = stockService;
    }

    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        return R.ok(stockService.list(keyword));
    }

    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> data) {
        return R.ok("出入库记录创建成功", stockService.create(data));
    }

    @PutMapping("/{id}")
    public R<Map<String, Object>> update(@PathVariable String id,
                                          @RequestBody Map<String, Object> data) {
        return R.ok("出入库记录更新成功", stockService.update(id, data));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        stockService.delete(id);
        return R.ok("出入库记录删除成功", null);
    }
}
