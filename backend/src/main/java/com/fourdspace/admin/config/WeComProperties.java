package com.fourdspace.admin.config;

import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 企业微信扫码登录配置。
 *
 * <p>secret 属于敏感信息，仓库中只保留环境变量占位，启动时通过
 * {@code WECOM_SECRET} 注入。</p>
 *
 * @author 4dspace
 */
@Data
@Component
@ConfigurationProperties(prefix = "wecom")
public class WeComProperties {

    /** 是否开启企业微信登录 */
    private boolean enabled;

    /** 企业 ID */
    private String corpId;

    /** 应用 AgentId */
    private String agentId;

    /** 应用 Secret */
    private String secret;

    /** 后端回调地址，必须与企业微信后台配置的授权回调域一致 */
    private String redirectUri;

    /** 登录完成后跳回的前端登录页地址 */
    private String frontendLoginUrl;

    /**
     * 配置是否完整可用。
     */
    public boolean configured() {
        return enabled && StringUtils.isNoneBlank(corpId, agentId, secret, redirectUri, frontendLoginUrl);
    }
}
