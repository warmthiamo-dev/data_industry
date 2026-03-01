package com.industrial.miniapp.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 华为 xDM-F 平台连接配置
 * 来源: delegates 配置文件
 */
@Data
@ConfigurationProperties(prefix = "xdmf")
public class XdmFProperties {

    /** xDM-F 云端服务地址（来源: delegate.domain） */
    private String baseUrl = "https://dme.cn-north-4.huaweicloud.com";

    /** xDM-F 动态 API 前缀 */
    private String apiPrefix = "/rdm_eb2541c62be04cc19c29bfefc76c160e_app/services/dynamic/api";

    /** xDM-F 应用 ID */
    private String applicationId = "rdm_eb2541c62be04cc19c29bfefc76c160e_app";

    /** 请求超时时间（毫秒） */
    private int timeout = 15000;

    /** 是否跳过 SSL 证书验证（delegate.ssl=false 时设为 true） */
    private boolean skipSsl = true;

    /** 华为云 IAM 认证配置 */
    private Iam iam = new Iam();

    /**
     * 构造完整的 xDM-F API URL
     * @param entity    实体名称，如 "Equipment"
     * @param operation 操作名称，如 "query"
     * @return 完整 URL，如 https://dme.cn-north-4.huaweicloud.com/rdm_.../api/Equipment/query
     */
    public String buildUrl(String entity, String operation) {
        return baseUrl + apiPrefix + "/" + entity + "/" + operation;
    }

    /**
     * 构造 xDM-F 公共服务 API URL（用于 TreeNode 等实体的树形操作）
     * 路径格式: {baseUrl}/{appId}/publicservices/api/{entity}/{operation}
     */
    public String buildPublicUrl(String entity, String operation) {
        return baseUrl + "/" + applicationId + "/publicservices/api/" + entity + "/" + operation;
    }

    /**
     * 构造 xDM-F 基础数据 API URL（用于系统实体如 MeasuringUnit）
     * 路径格式: {baseUrl}/{appId}/services/rdm/basic/api/{entity}/{operation}
     */
    public String buildBasicUrl(String entity, String operation) {
        return baseUrl + "/" + applicationId + "/services/rdm/basic/api/" + entity + "/" + operation;
    }

    /**
     * 华为云 IAM 认证子配置
     */
    @Data
    public static class Iam {
        /** IAM 认证端点 */
        private String endpoint = "https://iam.cn-north-4.myhuaweicloud.com";
        /** IAM 用户名（delegate.userName） */
        private String username = "partner";
        /** IAM 密码（delegate.password） */
        private String password = "ABCabc@123";
        /** IAM 账号域名（delegate.domainName） */
        private String domainName = "mc0ffee";
        /** 区域名称（delegate.regionName） */
        private String regionName = "cn-north-4";
    }
}
