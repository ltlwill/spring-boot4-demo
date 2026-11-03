package com.example.demo.controller;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.example.demo.common.api.R;
import com.example.demo.common.exception.BusinessException;
import com.example.demo.dto.LoginRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 认证接口：登录、登出、获取当前登录信息。
 *
 * @author example
 */
@Slf4j
@Tag(name = "认证管理", description = "登录、登出、令牌信息")
@RestController
@RequestMapping("/auth")
public class AuthController {

    /** 演示账号，实际项目应从数据库查询并校验密码（此处为脚手架演示） */
    private static final String DEMO_USERNAME = "admin";
    private static final String DEMO_PASSWORD = "123456";
    private static final Long DEMO_USER_ID = 1L;

    @Operation(summary = "登录", description = "登录成功后返回 Sa-Token 令牌，后续请求需在请求头携带该令牌")
    @PostMapping("/login")
    public R<Map<String, Object>> login(@Valid @RequestBody LoginRequest request) {
        // TODO 实际项目：根据用户名查询数据库用户，并校验加密后的密码
        if (!DEMO_USERNAME.equals(request.getUsername()) || !DEMO_PASSWORD.equals(request.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }

        // 会话登录，参数为账号唯一标识
        StpUtil.login(DEMO_USER_ID);

        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        Map<String, Object> data = new HashMap<>(4);
        data.put("tokenName", tokenInfo.getTokenName());
        data.put("tokenValue", tokenInfo.getTokenValue());
        data.put("loginId", StpUtil.getLoginId());
        log.info("用户登录成功: {}", request.getUsername());
        return R.ok("登录成功", data);
    }

    @Operation(summary = "登出", description = "注销当前登录会话")
    @PostMapping("/logout")
    public R<Void> logout() {
        StpUtil.logout();
        return R.ok("登出成功", null);
    }

    @Operation(summary = "获取当前登录信息")
    @PostMapping("/info")
    public R<Map<String, Object>> info() {
        StpUtil.checkLogin();
        Map<String, Object> data = new HashMap<>(4);
        data.put("loginId", StpUtil.getLoginId());
        data.put("tokenValue", StpUtil.getTokenValue());
        data.put("roles", StpUtil.getRoleList());
        data.put("permissions", StpUtil.getPermissionList());
        return R.ok(data);
    }
}
