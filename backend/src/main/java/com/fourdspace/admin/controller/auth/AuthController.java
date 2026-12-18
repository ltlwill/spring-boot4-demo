package com.fourdspace.admin.controller.auth;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.core.util.StrUtil;
import com.fourdspace.admin.audit.AuditLogRecorder;
import com.fourdspace.admin.audit.LoginAuthType;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.WeComProperties;
import com.fourdspace.admin.dto.auth.ChangePasswordRequest;
import com.fourdspace.admin.dto.auth.LoginRequest;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.service.system.menu.SysMenuService;
import com.fourdspace.admin.service.system.config.SysConfigService;
import com.fourdspace.admin.service.system.online.OnlineSessionService;
import com.fourdspace.admin.service.system.user.SysUserService;
import com.fourdspace.admin.service.auth.WeComAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证接口：登录、登出、获取当前登录信息。
 *
 * @author 4dspace
 */
@Slf4j
@Tag(name = "认证管理", description = "登录、登出、令牌信息")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final WeComAuthService weComAuthService;
    private final WeComProperties weComProperties;
    private final SysConfigService sysConfigService;
    private final OnlineSessionService onlineSessionService;
    private final SysMenuService menuService;
    private final SysUserService userService;
    private final AuditLogRecorder auditLogRecorder;

    @Operation(summary = "登录", description = "登录成功后返回 Sa-Token 令牌，后续请求需在请求头携带该令牌")
    @PostMapping("/login")
    public R<Map<String, Object>> login(@Valid @RequestBody LoginRequest request) {
        SysUser user;
        try {
            user = userService.authenticate(request.getUsername(), request.getPassword());
        } catch (RuntimeException e) {
            String message = e instanceof BusinessException ? e.getMessage() : "登录失败，请稍后重试";
            auditLogRecorder.recordLoginFailure(request.getUsername(), LoginAuthType.PASSWORD, message);
            throw e;
        }
        if (Boolean.TRUE.equals(request.getRememberMe())) {
            long rememberMeSeconds = sysConfigService.getAutoLoginSeconds();
            StpUtil.login(user.getId(), new SaLoginParameter()
                    .setTimeout(rememberMeSeconds)
                    .setActiveTimeout(rememberMeSeconds));
        } else {
            StpUtil.login(user.getId());
        }
        onlineSessionService.recordLoginMetadata(LoginAuthType.PASSWORD);

        auditLogRecorder.recordLoginSuccess(user.getId(), user.getUsername(), LoginAuthType.PASSWORD);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        Map<String, Object> data = new HashMap<>(4);
        data.put("tokenName", tokenInfo.getTokenName());
        data.put("tokenValue", tokenInfo.getTokenValue());
        data.put("loginId", StpUtil.getLoginId());
        log.info("用户登录成功: {}", request.getUsername());
        return R.ok("登录成功", data);
    }

    @Operation(summary = "当前登录用户修改密码", description = "校验当前密码后设置新密码，保留当前会话并注销该账号在其他设备的会话")
    @OperLog(module = "认证管理", action = "修改密码", type = OperType.UPDATE)
    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        userService.changePassword(userId, request.oldPassword(), request.newPassword());
        logoutOtherSessions(userId);
        return R.ok("密码修改成功", null);
    }

    private void logoutOtherSessions(long userId) {
        String currentToken = StpUtil.getTokenValue();
        try {
            List<String> tokens = StpUtil.getTokenValueListByLoginId(userId);
            for (String token : tokens) {
                if (!token.equals(currentToken)) {
                    StpUtil.logoutByTokenValue(token);
                }
            }
        } catch (Exception e) {
            log.warn("修改密码后清理其他会话失败: userId={}", userId, e);
        }
    }

    @Operation(summary = "登出", description = "注销当前登录会话")
    @PostMapping("/logout")
    public R<Void> logout() {
        Long userId = null;
        String username = null;
        try {
            if (StpUtil.isLogin()) {
                userId = StpUtil.getLoginIdAsLong();
                SysUser current = userService.getById(userId);
                username = current == null ? null : current.getUsername();
            }
        } catch (Exception e) {
            log.warn("登出时获取当前用户失败: {}", e.getMessage());
        }
        StpUtil.logout();
        if (userId != null) {
            auditLogRecorder.recordLogout(userId, username);
        }
        return R.ok("登出成功", null);
    }

    @Operation(summary = "获取当前登录信息")
    @PostMapping("/info")
    public R<Map<String, Object>> info() {
        StpUtil.checkLogin();
        Map<String, Object> data = new HashMap<>(16);
        SysUser current = userService.getById(StpUtil.getLoginIdAsLong());
        data.put("loginId", StpUtil.getLoginId());
        data.put("username", current == null ? null : current.getUsername());
        data.put("nickname", current == null ? null : current.getNickname());
        data.put("gender", current == null ? null : current.getGender());
        data.put("phone", current == null ? null : current.getPhone());
        data.put("email", current == null ? null : current.getEmail());
        data.put("hasPassword", current != null && StrUtil.isNotBlank(current.getPassword()));
        data.put("tokenValue", StpUtil.getTokenValue());
        data.put("roles", StpUtil.getRoleList());
        data.put("permissions", StpUtil.getPermissionList());
        data.put("menus", menuService.userMenus(StpUtil.getLoginIdAsLong()));
        return R.ok(data);
    }

    @Operation(summary = "登录页配置")
    @GetMapping("/login-config")
    public R<Map<String, Object>> loginConfig() {
        Map<String, Object> data = new HashMap<>(1);
        data.put("autoLoginDays", sysConfigService.getAutoLoginDays());
        return R.ok(data);
    }

    @Operation(summary = "企业微信登录是否可用")
    @GetMapping("/wecom/status")
    public R<Map<String, Object>> wecomStatus() {
        Map<String, Object> data = new HashMap<>(1);
        data.put("enabled", weComAuthService.isConfigured());
        return R.ok(data);
    }

    @Operation(summary = "企业微信内嵌二维码登录参数")
    @GetMapping("/wecom/qr-config")
    public R<Map<String, Object>> wecomQrConfig() {
        return R.ok(weComAuthService.buildQrConfig());
    }

    @Operation(summary = "企业微信授权回调")
    @GetMapping("/wecom/callback")
    public ResponseEntity<Void> wecomCallback(@RequestParam(required = false) String code,
                                              @RequestParam(required = false) String state) {
        String returnUrl = weComAuthService.consumeState(state);
        if (returnUrl == null) {
            String message = "登录状态已过期，请重新扫码";
            auditLogRecorder.recordLoginFailure(null, LoginAuthType.WECOM, message);
            return redirect(errorRedirect(weComProperties.getFrontendLoginUrl(), message));
        }
        try {
            if (StrUtil.isBlank(code)) {
                throw new BusinessException("企业微信授权已取消或已过期");
            }
            return redirect(weComAuthService.handleCallback(code, returnUrl));
        } catch (BusinessException e) {
            log.warn("企业微信扫码登录失败: {}", e.getMessage());
            auditLogRecorder.recordLoginFailure(null, LoginAuthType.WECOM, e.getMessage());
            return redirect(errorRedirect(returnUrl, e.getMessage()));
        } catch (Exception e) {
            log.error("企业微信扫码登录异常", e);
            String message = "企业微信登录失败，请稍后重试";
            auditLogRecorder.recordLoginFailure(null, LoginAuthType.WECOM, message);
            return redirect(errorRedirect(returnUrl, message));
        }
    }

    @Operation(summary = "企业微信一次性凭证换取登录令牌")
    @GetMapping("/wecom/exchange")
    public R<Map<String, Object>> wecomExchange(@RequestParam String ticket) {
        Map<String, Object> data;
        try {
            data = weComAuthService.exchangeTicket(ticket);
        } catch (RuntimeException e) {
            auditLogRecorder.recordLoginFailure(null, LoginAuthType.WECOM, "登录凭证换取失败，请重新扫码");
            throw e;
        }
        if (data == null) {
            String message = "登录凭证已失效，请重新扫码";
            auditLogRecorder.recordLoginFailure(null, LoginAuthType.WECOM, message);
            throw new BusinessException(message);
        }
        return R.ok("登录成功", data);
    }

    private ResponseEntity<Void> redirect(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }

    private String errorRedirect(String baseUrl, String message) {
        String url = StrUtil.blankToDefault(baseUrl, "/login");
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + "wecomError=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
    }
}
