package com.fourdspace.admin.audit;

import com.fourdspace.admin.config.AuditProperties;
import com.fourdspace.admin.entity.system.log.SysLoginLog;
import com.fourdspace.admin.entity.system.log.SysOperLog;
import com.fourdspace.admin.service.system.config.SysConfigService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 在请求线程内采集审计上下文并发布异步事件。
 *
 * @author 4dspace
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditLogRecorder {

    private final ApplicationEventPublisher publisher;
    private final AuditProperties properties;
    private final SysConfigService configService;
    private final AuditLogSanitizer sanitizer;
    private final ClientIpResolver clientIpResolver;

    public void recordOperLog(SysOperLog entry) {
        if (entry == null) {
            return;
        }
        try {
            if (entry.getOperTime() == null) {
                entry.setOperTime(LocalDateTime.now());
            }
            entry.setUsername(sanitizer.truncate(entry.getUsername(), 64));
            entry.setModule(sanitizer.truncate(entry.getModule(), 64));
            entry.setAction(sanitizer.truncate(entry.getAction(), 64));
            entry.setMethod(sanitizer.truncate(entry.getMethod(), 255));
            entry.setRequestMethod(sanitizer.truncate(entry.getRequestMethod(), 10));
            entry.setRequestUrl(sanitizer.truncate(entry.getRequestUrl(), 500));
            entry.setRequestParams(sanitizer.truncate(entry.getRequestParams(), properties.getMaxParamLength()));
            entry.setResponseMessage(sanitizer.message(entry.getResponseMessage()));
            entry.setErrorMessage(sanitizer.error(entry.getErrorMessage()));
            entry.setClientIp(sanitizer.truncate(entry.getClientIp(), 64));
            entry.setUserAgent(sanitizer.truncate(entry.getUserAgent(), 500));
            publisher.publishEvent(new OperLogEvent(entry));
        } catch (Exception e) {
            log.warn("发布操作日志事件失败: {}", e.getClass().getSimpleName());
        }
    }

    public void recordLoginSuccess(Long userId, String username, LoginAuthType authType) {
        recordLogin(buildLogin(userId, username, LoginEventType.LOGIN, authType, 1, "登录成功"));
    }

    public void recordLoginFailure(String username, LoginAuthType authType, String message) {
        String reason = message == null || message.isBlank() ? "登录失败" : message;
        recordLogin(buildLogin(null, username, LoginEventType.LOGIN, authType, 0, reason));
    }

    public void recordLogout(Long userId, String username) {
        recordLogin(buildLogin(userId, username, LoginEventType.LOGOUT, LoginAuthType.SESSION, 1, "退出成功"));
    }

    private SysLoginLog buildLogin(Long userId, String username, LoginEventType eventType,
                                   LoginAuthType authType, int status, String message) {
        SysLoginLog entry = new SysLoginLog();
        entry.setUserId(userId);
        entry.setUsername(sanitizer.truncate(username, 64));
        entry.setEventType(eventType.getCode());
        entry.setAuthType(authType.getCode());
        entry.setStatus(status);
        entry.setMessage(sanitizer.message(message));
        entry.setLoginTime(LocalDateTime.now());
        HttpServletRequest request = currentRequest();
        if (request != null) {
            entry.setClientIp(sanitizer.truncate(clientIpResolver.resolveIp(request), 64));
            entry.setUserAgent(sanitizer.truncate(clientIpResolver.resolveUserAgent(request), 500));
        }
        return entry;
    }

    private void recordLogin(SysLoginLog entry) {
        if (!configService.isLoginLogEnabled()) {
            return;
        }
        try {
            publisher.publishEvent(new LoginLogEvent(entry));
        } catch (Exception e) {
            log.warn("发布登录日志事件失败: {}", e.getClass().getSimpleName());
        }
    }

    public HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest();
        }
        return null;
    }
}
