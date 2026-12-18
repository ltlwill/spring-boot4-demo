package com.fourdspace.admin.audit;

import cn.hutool.core.util.StrUtil;
import com.fourdspace.admin.config.AuditProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 客户端 IP 与 UA 解析：默认只信任直连地址，可信代理才读取转发头。
 *
 * @author 4dspace
 */
@Component
@RequiredArgsConstructor
public class ClientIpResolver {

    private static final int MAX_IP_LENGTH = 64;
    private static final int MAX_UA_LENGTH = 500;

    private final AuditProperties properties;

    public String resolveIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String remote = clean(request.getRemoteAddr());
        if (remote != null && trusted(remote)) {
            String forwarded = firstForwarded(request.getHeader("X-Forwarded-For"));
            if (forwarded != null) {
                return truncate(forwarded, MAX_IP_LENGTH);
            }
            String realIp = clean(request.getHeader("X-Real-IP"));
            if (realIp != null) {
                return truncate(realIp, MAX_IP_LENGTH);
            }
        }
        return truncate(remote, MAX_IP_LENGTH);
    }

    public String resolveUserAgent(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String ua = request.getHeader("User-Agent");
        return truncate(clean(ua), MAX_UA_LENGTH);
    }

    private boolean trusted(String remote) {
        List<String> proxies = properties.getTrustedProxies();
        if (proxies == null) {
            return false;
        }
        for (String proxy : proxies) {
            if (proxy != null && remote.equals(proxy.trim())) {
                return true;
            }
        }
        return false;
    }

    private String firstForwarded(String header) {
        if (StrUtil.isBlank(header)) {
            return null;
        }
        for (String part : header.split(",")) {
            String candidate = clean(part);
            if (candidate != null && !"unknown".equalsIgnoreCase(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private String clean(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        String cleaned = value.replaceAll("[\\r\\n\\t]", "").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
