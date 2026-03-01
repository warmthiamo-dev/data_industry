package com.industrial.miniapp.xdmf;

import com.industrial.miniapp.config.XdmFProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.*;

/**
 * 华为云 IAM Token 管理服务
 * <p>
 * 通过华为云 IAM 接口获取 X-Auth-Token，用于访问 xDM-F (DME) 平台 API。
 * Token 会被缓存，过期前自动刷新。
 * <p>
 * IAM 认证流程：
 * POST {endpoint}/v3/auth/tokens
 * Body: { auth: { identity: { methods: ["password"], password: { user: { name, password, domain: { name } } } },
 *                 scope: { project: { name: regionName } } } }
 * 响应头 X-Subject-Token 即为 Token
 * <p>
 * 来源: delegates 配置
 *   endpoint:   https://iam.cn-north-4.myhuaweicloud.com
 *   userName:   partner
 *   password:   ABCabc@123
 *   domainName: mc0ffee
 *   regionName: cn-north-4
 */
@Slf4j
@Service
public class IamTokenService {

    private final XdmFProperties properties;
    private final RestTemplate iamRestTemplate;

    /** 缓存的 Token */
    private volatile String cachedToken;
    /** Token 过期时间（提前 5 分钟刷新） */
    private volatile Instant tokenExpireAt = Instant.EPOCH;

    /** Token 有效期：默认 23 小时（IAM Token 通常 24h 有效，提前 1h 刷新） */
    private static final long TOKEN_TTL_SECONDS = 23 * 3600;

    public IamTokenService(XdmFProperties properties) {
        this.properties = properties;
        // IAM 请求使用独立的 RestTemplate，不受 xDM-F 超时配置影响
        this.iamRestTemplate = new RestTemplate();
    }

    /**
     * 获取有效的 IAM Token（自动缓存和刷新）
     *
     * @return X-Auth-Token 值
     */
    public synchronized String getToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpireAt)) {
            return cachedToken;
        }
        return refreshToken();
    }

    /**
     * 强制刷新 Token
     */
    public synchronized String refreshToken() {
        log.info("正在从华为云 IAM 获取 Token ...");
        XdmFProperties.Iam iam = properties.getIam();

        String url = iam.getEndpoint() + "/v3/auth/tokens";

        // 构造 IAM 认证请求体
        Map<String, Object> body = buildAuthBody(iam);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = iamRestTemplate.exchange(
                    url, HttpMethod.POST, request, Map.class);

            // Token 在响应头 X-Subject-Token 中
            String token = response.getHeaders().getFirst("X-Subject-Token");
            if (token == null || token.isEmpty()) {
                throw new RuntimeException("IAM 响应中未找到 X-Subject-Token");
            }

            this.cachedToken = token;
            this.tokenExpireAt = Instant.now().plusSeconds(TOKEN_TTL_SECONDS);

            log.info("IAM Token 获取成功，有效期至: {}", tokenExpireAt);
            return token;

        } catch (Exception e) {
            log.error("IAM Token 获取失败: {}", e.getMessage(), e);
            throw new RuntimeException("华为云 IAM 认证失败: " + e.getMessage(), e);
        }
    }

    /**
     * 构造 IAM v3 认证请求体
     * <pre>
     * {
     *   "auth": {
     *     "identity": {
     *       "methods": ["password"],
     *       "password": {
     *         "user": {
     *           "name": "partner",
     *           "password": "ABCabc@123",
     *           "domain": { "name": "mc0ffee" }
     *         }
     *       }
     *     },
     *     "scope": {
     *       "project": { "name": "cn-north-4" }
     *     }
     *   }
     * }
     * </pre>
     */
    private Map<String, Object> buildAuthBody(XdmFProperties.Iam iam) {
        // domain
        Map<String, Object> domain = new LinkedHashMap<>();
        domain.put("name", iam.getDomainName());

        // user
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", iam.getUsername());
        user.put("password", iam.getPassword());
        user.put("domain", domain);

        // password
        Map<String, Object> password = new LinkedHashMap<>();
        password.put("user", user);

        // identity
        Map<String, Object> identity = new LinkedHashMap<>();
        identity.put("methods", Collections.singletonList("password"));
        identity.put("password", password);

        // scope (project-level)
        Map<String, Object> project = new LinkedHashMap<>();
        project.put("name", iam.getRegionName());

        Map<String, Object> scope = new LinkedHashMap<>();
        scope.put("project", project);

        // auth
        Map<String, Object> auth = new LinkedHashMap<>();
        auth.put("identity", identity);
        auth.put("scope", scope);

        // body
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("auth", auth);
        return body;
    }
}
