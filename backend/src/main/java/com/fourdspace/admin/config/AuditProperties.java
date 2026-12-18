package com.fourdspace.admin.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

/**
 * 操作日志与登录日志配置。
 *
 * @author 4dspace
 */
@Slf4j
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "adm.audit")
public class AuditProperties {

    @Valid
    private OperLog operLog = new OperLog();

    @Valid
    private LoginLog loginLog = new LoginLog();

    @Valid
    private Async async = new Async();

    /** 日志保留天数（供清理任务读取） */
    @Min(1)
    private int retentionDays = 180;

    @Min(16)
    private int maxParamLength = 2000;

    @Min(16)
    private int maxMessageLength = 500;

    @Min(16)
    private int maxErrorLength = 1000;

    /** 仅当直连地址命中这些可信代理时才解析 X-Forwarded-For / X-Real-IP */
    private List<String> trustedProxies = new ArrayList<>();

    @PostConstruct
    void logSwitches() {
        log.info("审计日志默认开关（系统参数未配置时回退）: 操作日志={}，登录日志={}",
                operLog.isEnabled() ? "开启" : "关闭",
                loginLog.isEnabled() ? "开启" : "关闭");
    }

    @Data
    public static class OperLog {
        private boolean enabled = true;
    }

    @Data
    public static class LoginLog {
        private boolean enabled = true;
    }

    @Data
    public static class Async {
        @Min(1)
        private int corePoolSize = 2;
        @Min(1)
        private int maxPoolSize = 4;
        @Min(1)
        private int queueCapacity = 1000;
        @Min(1)
        private int awaitTerminationSeconds = 5;
    }
}
