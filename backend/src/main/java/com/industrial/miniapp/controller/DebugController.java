package com.industrial.miniapp.controller;

import com.industrial.miniapp.xdmf.XdmFClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 调试用 API —— 查询 xDM-F 系统实体（如 MeasuringUnit）
 * 仅用于开发阶段排查问题，生产环境应移除或加权限
 */
@Slf4j
@RestController
@RequestMapping("/api/debug")
public class DebugController {

    private final XdmFClient xdmfClient;

    public DebugController(XdmFClient xdmfClient) {
        this.xdmfClient = xdmfClient;
    }

    /**
     * 查询 xDM-F 中指定实体的数据（通用调试接口）
     * 示例: GET /api/debug/xdmf/MeasuringUnit/find
     *       GET /api/debug/xdmf/Equipment/find
     */
    @GetMapping("/xdmf/{entity}/{operation}")
    public ResponseEntity<Map<String, Object>> queryEntity(
            @PathVariable String entity,
            @PathVariable String operation) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("entity", entity);
        result.put("operation", operation);

        try {
            List<Map<String, Object>> data = xdmfClient.query(entity, operation, Collections.emptyList());
            result.put("count", data.size());
            result.put("data", data);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            result.put("error", e.getMessage());
            return ResponseEntity.ok(result);
        }
    }

    /**
     * 直接调用 xDM-F API 并返回原始响应
     * 示例: GET /api/debug/xdmf-raw/MeasuringUnit/find
     */
    @GetMapping("/xdmf-raw/{entity}/{operation}")
    public ResponseEntity<Map<String, Object>> rawCall(
            @PathVariable String entity,
            @PathVariable String operation) {
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("isNeedTotal", true);
            Map<String, Object> response = xdmfClient.callPaged(entity, operation, params, 1, 100);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", e.getMessage());
            return ResponseEntity.ok(error);
        }
    }
}
