package com.fourdspace.admin.config;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 登录认证配置。
 *
 * @author 4dspace
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    /** 勾选自动登录后的令牌有效期（天） */
    @Min(1)
    private int autoLoginDays = 30;

    /**
     * 自动登录令牌有效期（秒）。
     */
    public long autoLoginSeconds() {
        return autoLoginDays * 86400L;
    }
}
