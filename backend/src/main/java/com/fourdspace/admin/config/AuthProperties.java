package com.fourdspace.admin.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 登录认证配置（作为系统参数未配置时的回退默认值）。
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
    @Max(365)
    private int autoLoginDays = 30;

    /** 连续登录失败次数上限，0 表示不限制 */
    @Min(0)
    @Max(100)
    private int maxFailCount = 5;

    /** 达到失败上限后的锁定时长（分钟） */
    @Min(1)
    @Max(1440)
    private int lockMinutes = 15;

    /** 新增/重置/修改密码的最小长度 */
    @Min(6)
    @Max(64)
    private int passwordMinLength = 8;

    /**
     * 自动登录令牌有效期（秒）。
     */
    public long autoLoginSeconds() {
        return autoLoginDays * 86400L;
    }
}
