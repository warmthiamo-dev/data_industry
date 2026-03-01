package com.industrial.miniapp;

import com.industrial.miniapp.config.XdmFProperties;
import com.industrial.miniapp.xdmf.IamTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Slf4j
@SpringBootApplication
@EnableConfigurationProperties(XdmFProperties.class)
public class MiniAppApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniAppApplication.class, args);
    }

    /**
     * 启动时打印连接信息、预获取 IAM Token 并测试 xDM-F 连通性
     */
    @Bean
    public CommandLineRunner startupRunner(XdmFProperties props, IamTokenService iamTokenService,
                                           RestTemplate restTemplate) {
        return args -> {
            log.info("============================================================");
            log.info("  工业管理 MiniApp 后端启动完成");
            log.info("============================================================");
            log.info("  本地服务端口:   http://localhost:9090");
            log.info("  H2 控制台:      http://localhost:9090/h2-console");
            log.info("  xDM-F 地址:     {}", props.getBaseUrl());
            log.info("  xDM-F API前缀:  {}", props.getApiPrefix());
            log.info("  xDM-F 应用ID:   {}", props.getApplicationId());
            log.info("  IAM 端点:       {}", props.getIam().getEndpoint());
            log.info("  IAM 用户:       {}", props.getIam().getUsername());
            log.info("  IAM 域名:       {}", props.getIam().getDomainName());
            log.info("  IAM 区域:       {}", props.getIam().getRegionName());
            log.info("  SSL 跳过验证:   {}", props.isSkipSsl());
            log.info("------------------------------------------------------------");

            // ---- 1) 预获取 IAM Token ----
            String token = null;
            log.info("  [1/2] 正在预获取华为云 IAM Token ...");
            try {
                token = iamTokenService.getToken();
                log.info("  IAM Token 获取成功! (前16位: {}...)", token.substring(0, Math.min(16, token.length())));
            } catch (Exception e) {
                log.warn("  IAM Token 获取失败: {}", e.getMessage());
                log.warn("  xDM-F 功能暂不可用，请检查 IAM 配置和网络连接");
                log.info("============================================================");
                return;
            }

            // ---- 2) 测试 xDM-F API 连通性 ----
            log.info("  [2/2] 正在测试 xDM-F API 连通性 ...");

            // 尝试多种可能的 API 路径格式
            String subAppId = props.getApplicationId();
            String[][] pathPatterns = {
                // { 描述, api前缀 }
                {"当前配置", props.getApiPrefix()},
                {"publicservices", "/" + subAppId + "/publicservices/api"},
                {"services/rdm/basic", "/" + subAppId + "/services/rdm/basic/api"},
            };

            Map<String, Object> testBody = new LinkedHashMap<>();
            testBody.put("params", Map.of("isNeedTotal", true, "curPage", 1, "pageSize", 1));
            testBody.put("applicationId", subAppId);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
            headers.set("X-Auth-Token", token);

            String workingPrefix = null;

            for (String[] pattern : pathPatterns) {
                String desc = pattern[0];
                String prefix = pattern[1];
                String testUrl = props.getBaseUrl() + prefix + "/Equipment/query";

                log.info("  测试路径 [{}]: {}", desc, testUrl);
                try {
                    ResponseEntity<String> resp = restTemplate.exchange(
                            testUrl, HttpMethod.POST,
                            new HttpEntity<>(testBody, headers), String.class);
                    log.info("  ✓ 路径 [{}] 可用! 状态码: {} | 响应: {}",
                            desc, resp.getStatusCode(),
                            truncate(resp.getBody(), 200));
                    workingPrefix = prefix;
                    break;
                } catch (Exception e) {
                    String errMsg = e.getMessage();
                    if (errMsg != null && errMsg.length() > 200) errMsg = errMsg.substring(0, 200) + "...";
                    log.warn("  ✗ 路径 [{}] 不可用: {}", desc, errMsg);
                }
            }

            if (workingPrefix != null && !workingPrefix.equals(props.getApiPrefix())) {
                log.info("  ★ 发现可用路径与当前配置不同!");
                log.info("    当前配置 api-prefix: {}", props.getApiPrefix());
                log.info("    可用的 api-prefix:   {}", workingPrefix);
                log.info("    请更新 application.yml 中 xdmf.api-prefix 为: {}", workingPrefix);
                // 自动切换到可用路径
                props.setApiPrefix(workingPrefix);
                log.info("    已自动切换到可用路径（本次运行有效）");
            } else if (workingPrefix == null) {
                log.error("  ✗ 所有路径均不可用! xDM-F API 调用将会失败");
                log.error("  请检查:");
                log.error("    1. 数据模型是否已部署到华为云 DME");
                log.error("    2. application.yml 中 xdmf.api-prefix 是否正确");
                log.error("    3. 华为云 DME 服务是否正常运行");
                log.error("  当前完整 URL 示例: {}", props.buildUrl("Equipment", "query"));
            }

            log.info("============================================================");
        };
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}
