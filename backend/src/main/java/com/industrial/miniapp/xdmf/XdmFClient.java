package com.industrial.miniapp.xdmf;

import com.industrial.miniapp.config.XdmFProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * 华为 xDM-F 平台通用 HTTP 客户端
 * <p>
 * 所有 xDM-F API 均为 POST 方法，请求体统一为：
 * <pre>
 * {
 *   "params": { ... },          // 实际参数（结构因操作而异）
 *   "applicationId": "app-id"   // 应用ID
 * }
 * </pre>
 * <p>
 * 认证方式：通过 IamTokenService 从华为云 IAM 获取 X-Auth-Token，
 * Token 会自动缓存和刷新。
 */
@Slf4j
@Component
public class XdmFClient {

    private final RestTemplate restTemplate;
    private final XdmFProperties properties;
    private final IamTokenService iamTokenService;

    public XdmFClient(RestTemplate restTemplate, XdmFProperties properties,
                      IamTokenService iamTokenService) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.iamTokenService = iamTokenService;
    }

    // ==================== 核心请求方法 ====================

    /**
     * 调用 xDM-F API（不带分页参数）
     *
     * @param entity    实体名称，如 "Equipment"、"Part"
     * @param operation 操作名称，如 "query"、"create"、"logicalDelete"
     * @param params    请求参数对象（将被包装到 params 字段中）
     * @return xDM-F 响应体 Map
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> call(String entity, String operation, Object params) {
        String url = properties.buildUrl(entity, operation);
        return doPost(url, params);
    }

    /**
     * 调用 xDM-F API（带分页查询参数）
     * 分页参数通过 URL Query String 传递
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> callPaged(String entity, String operation, Object params,
                                         int curPage, int pageSize) {
        String url = properties.buildUrl(entity, operation)
                + "?curPage=" + curPage + "&pageSize=" + pageSize;
        return doPost(url, params);
    }

    // ==================== 公共服务 API（publicservices，用于 TreeNode 实体） ====================

    /**
     * 调用 xDM-F 公共服务 API（不带分页）
     * 路径: /{appId}/publicservices/api/{entity}/{operation}
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> callPublic(String entity, String operation, Object params) {
        String url = properties.buildPublicUrl(entity, operation);
        return doPost(url, params);
    }

    /**
     * 调用 xDM-F 公共服务 API（带分页）
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> callPublicPaged(String entity, String operation, Object params,
                                                int curPage, int pageSize) {
        String url = properties.buildPublicUrl(entity, operation)
                + "?curPage=" + curPage + "&pageSize=" + pageSize;
        return doPost(url, params);
    }

    /**
     * 通过公共服务 API 查询实体列表（用于 TreeNode 实体）
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> queryPublic(String entity, String operation,
                                                  List<Map<String, Object>> conditions) {
        Map<String, Object> queryParams = new HashMap<>();
        queryParams.put("isNeedTotal", true);

        if (conditions != null && !conditions.isEmpty()) {
            Map<String, Object> filter = new HashMap<>();
            filter.put("joiner", "and");
            filter.put("conditions", conditions);
            queryParams.put("filter", filter);
        }

        Map<String, Object> response = callPublicPaged(entity, operation, queryParams, 1, 1000);
        Object result = response.get("result");

        if ("SUCCESS".equals(result)) {
            Object data = response.get("data");
            List<Map<String, Object>> list = extractList(data);
            if (list != null) {
                log.info("xDM-F queryPublic {}/{} 返回 {} 条数据", entity, operation, list.size());
                return list;
            }
            log.warn("xDM-F queryPublic {}/{} 返回 SUCCESS 但无法提取列表 | data={}", entity, operation, data);
            return Collections.emptyList();
        }

        log.error("xDM-F queryPublic {}/{} 失败 | result={} | errors={}", entity, operation, result, response.get("errors"));
        return Collections.emptyList();
    }

    /**
     * 通过公共服务 API 创建实体
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> createPublic(String entity, String operation, Map<String, Object> dto) {
        log.info(">>> xDM-F createPublic {}/{} | 请求DTO: {}", entity, operation, dto);
        Map<String, Object> response = callPublic(entity, operation, dto);
        Object result = response.get("result");
        if ("SUCCESS".equals(result)) {
            Object data = response.get("data");
            if (data instanceof Map) return (Map<String, Object>) data;
            if (data instanceof List && !((List<?>) data).isEmpty()) return (Map<String, Object>) ((List<?>) data).get(0);
        }
        Object errors = response.get("errors");
        if (errors == null) errors = response.get("error_msg");
        throw new RuntimeException("xDM-F " + entity + "/" + operation + " 创建失败: " + (errors != null ? errors : "result=" + result));
    }

    // ==================== 便捷方法 ====================

    /**
     * 查询实体列表（通用查询）
     *
     * @param entity  实体名称
     * @param operation 查询操作名（如 "query"、"statics"）
     * @param conditions 查询条件列表
     * @return 数据列表
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> query(String entity, String operation,
                                            List<Map<String, Object>> conditions) {
        Map<String, Object> queryParams = new HashMap<>();
        queryParams.put("isNeedTotal", true);

        if (conditions != null && !conditions.isEmpty()) {
            Map<String, Object> filter = new HashMap<>();
            filter.put("joiner", "and");
            filter.put("conditions", conditions);
            queryParams.put("filter", filter);
        }

        // 分页参数通过 URL Query String 传递（符合 OpenAPI 规范）
        Map<String, Object> response = callPaged(entity, operation, queryParams, 1, 1000);
        Object result = response.get("result");

        if ("SUCCESS".equals(result)) {
            Object data = response.get("data");
            List<Map<String, Object>> list = extractList(data);
            if (list != null) {
                log.info("xDM-F query {}/{} 返回 {} 条数据", entity, operation, list.size());
                if (!list.isEmpty()) {
                    log.info("xDM-F query {}/{} 第一条数据键集: {}", entity, operation, list.get(0).keySet());
                    log.info("xDM-F query {}/{} 第一条数据内容: {}", entity, operation, list.get(0));
                }
                return list;
            }
            log.warn("xDM-F query {}/{} 返回 SUCCESS 但无法提取列表 | data类型={} | data={}",
                    entity, operation,
                    data != null ? data.getClass().getSimpleName() : "null", data);
            return Collections.emptyList();
        }

        // 非 SUCCESS 时记录详细错误信息
        Object errors = response.get("errors");
        log.error("xDM-F query {}/{} 失败 | result={} | errors={} | 完整响应: {}",
                entity, operation, result, errors, response);
        return Collections.emptyList();
    }

    /**
     * 从 xDM-F 响应的 data 中提取列表.
     * 支持两种格式:
     *   1. data 直接是 List: [{...}, {...}]
     *   2. data 是分页包装 Map: {totalRecord: n, pageRecords: [{...}], ...}
     *      常见的列表键名: pageRecords, results, data, items, records
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractList(Object data) {
        if (data instanceof List) {
            return (List<Map<String, Object>>) data;
        }
        if (data instanceof Map) {
            Map<String, Object> dataMap = (Map<String, Object>) data;
            // 尝试常见的分页结果键名
            for (String key : List.of("pageRecords", "results", "data", "items", "records", "list")) {
                Object inner = dataMap.get(key);
                if (inner instanceof List) {
                    log.info("从分页包装中提取列表, 键名={}, 条数={}", key, ((List<?>) inner).size());
                    return (List<Map<String, Object>>) inner;
                }
            }
            log.warn("data 是 Map 但未找到列表字段, 可用键: {}", dataMap.keySet());
        }
        return null;
    }

    /**
     * 创建单个实体
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> create(String entity, String operation, Map<String, Object> dto) {
        log.info(">>> xDM-F create {}/{} | 请求DTO: {}", entity, operation, dto);
        Map<String, Object> response = call(entity, operation, dto);
        Object result = response.get("result");
        if ("SUCCESS".equals(result)) {
            Object data = response.get("data");
            if (data instanceof Map) {
                return (Map<String, Object>) data;
            }
            if (data instanceof List && !((List<?>) data).isEmpty()) {
                return (Map<String, Object>) ((List<?>) data).get(0);
            }
            log.warn("xDM-F create {}/{} 返回 SUCCESS 但 data 为空或类型异常: {}", entity, operation, data);
        }
        // 提取错误信息：xDM-F 可能在 errors / error_msg / error / message 字段返回详情
        Object errors = response.get("errors");
        if (errors == null) errors = response.get("error_msg");
        if (errors == null) errors = response.get("error");
        if (errors == null) errors = response.get("message");
        String errorCode = response.get("error_code") != null ? response.get("error_code").toString() : null;
        log.error("xDM-F create {}/{} 失败 | result={} | error_code={} | errors={} | 完整响应: {}",
                entity, operation, result, errorCode, errors, response);
        throw new RuntimeException("xDM-F " + entity + "/" + operation + " 创建失败: "
                + (errors != null ? errors : "result=" + result));
    }

    /**
     * 批量创建实体
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> batchCreate(String entity, String operation,
                                                  List<Map<String, Object>> dtoList) {
        Map<String, Object> response = call(entity, operation, dtoList);
        Object result = response.get("result");
        if ("SUCCESS".equals(result)) {
            Object data = response.get("data");
            if (data instanceof List) {
                return (List<Map<String, Object>>) data;
            }
        }
        throw new RuntimeException("xDM-F " + entity + "/" + operation + " 失败: " + response.get("errors"));
    }

    /**
     * 逻辑删除实体
     *
     * @param entity    实体名称
     * @param operation 删除操作名（如 "logicalDelete"、"batchLogicalDelete"）
     * @param xdmfId    xDM-F 内部 ID
     * @param modifier  操作人（可为空）
     */
    public void logicalDelete(String entity, String operation, String xdmfId, String modifier) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", xdmfId);
        if (modifier != null) {
            params.put("modifier", modifier);
        }
        Map<String, Object> response = call(entity, operation, params);
        log.info("{}/{} 删除响应: {}", entity, operation, response);
        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            Object errors = response.get("errors");
            Object errorMsg = response.get("error_msg");
            Object errorCode = response.get("error_code");
            throw new RuntimeException("xDM-F " + entity + "/" + operation + " 删除失败: errors=" + errors + ", error_msg=" + errorMsg + ", error_code=" + errorCode);
        }
    }

    /**
     * 批量逻辑删除
     */
    public void batchLogicalDelete(String entity, String operation, List<String> xdmfIds, String modifier) {
        List<Map<String, Object>> objects = new ArrayList<>();
        for (String id : xdmfIds) {
            Map<String, Object> obj = new HashMap<>();
            obj.put("id", id);
            if (modifier != null) {
                obj.put("modifier", modifier);
            }
            objects.add(obj);
        }
        Map<String, Object> response = call(entity, operation, objects);
        Object result = response.get("result");
        if (!"SUCCESS".equals(result)) {
            throw new RuntimeException("xDM-F 批量删除失败: " + response.get("errors"));
        }
    }

    /**
     * 通过基础数据 API 查询系统实体（如 MeasuringUnit）
     * 基础数据 API 路径: /{appId}/services/rdm/basic/api/{entity}/{operation}
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> queryBasic(String entity, String operation) {
        String url = properties.buildBasicUrl(entity, operation)
                + "?curPage=1&pageSize=100";
        try {
            Map<String, Object> response = doPost(url, new HashMap<>());
            Object result = response.get("result");
            if ("SUCCESS".equals(result)) {
                Object data = response.get("data");
                List<Map<String, Object>> list = extractList(data);
                if (list != null && !list.isEmpty()) {
                    return list;
                }
            }
            log.warn("queryBasic {}/{} 响应: result={}, data={}", entity, operation, result, response.get("data"));
        } catch (Exception e) {
            log.warn("queryBasic {}/{} 失败: {}", entity, operation, e.getMessage());
        }
        return Collections.emptyList();
    }

    // ==================== 查询条件构建工具 ====================

    /**
     * 构建单个查询条件
     */
    public static Map<String, Object> condition(String fieldName, String operator, String... values) {
        Map<String, Object> cond = new HashMap<>();
        cond.put("conditionName", fieldName);
        cond.put("operator", operator);
        cond.put("conditionValues", Arrays.asList(values));
        return cond;
    }

    /**
     * 构建精确匹配条件
     */
    public static Map<String, Object> eq(String fieldName, String value) {
        return condition(fieldName, "=", value);
    }

    /**
     * 构建模糊匹配条件
     */
    public static Map<String, Object> like(String fieldName, String value) {
        return condition(fieldName, "like", value);
    }

    // ==================== 内部方法 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> doPost(String url, Object params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("params", params);
        body.put("applicationId", properties.getApplicationId());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));

        // 通过 IAM 自动获取 Token（带缓存和自动刷新）
        try {
            String token = iamTokenService.getToken();
            headers.set("X-Auth-Token", token);
        } catch (Exception e) {
            log.warn("IAM Token 获取失败，尝试无 Token 请求: {}", e.getMessage());
        }

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        log.info(">>> xDM-F POST {} | body: {}", url, body);
        try {
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, request, Map.class);
            Map<String, Object> responseBody = response.getBody();
            log.info("<<< xDM-F Response [{}]: {}", response.getStatusCode(), responseBody);

            // 记录非 SUCCESS 响应以便快速排查
            if (responseBody != null && !"SUCCESS".equals(responseBody.get("result"))) {
                log.warn("<<< xDM-F 非 SUCCESS 响应 | URL: {} | result: {} | errors: {}",
                        url, responseBody.get("result"), responseBody.get("errors"));
            }

            return responseBody != null ? responseBody : Collections.emptyMap();
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            // 4xx / 5xx —— 提取响应体中的详细错误信息
            String respBody = e.getResponseBodyAsString();
            log.error("xDM-F API 调用失败 [{}] | URL: {} | 响应体: {}", e.getStatusCode(), url, respBody);
            throw new RuntimeException("xDM-F 调用失败 [" + e.getStatusCode() + "]"
                    + "\n  URL: " + url
                    + "\n  响应: " + respBody, e);
        } catch (RestClientException e) {
            log.error("xDM-F API 网络错误 | URL: {} | 异常: {}", url, e.getMessage());
            throw new RuntimeException("xDM-F 网络错误: " + e.getMessage() + " | URL: " + url, e);
        }
    }
}
