package com.fourdspace.admin.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 认证鉴权配置。
 *
 * <p>通过注册 {@link SaInterceptor} 拦截器实现：</p>
 * <ul>
 *     <li>基于路由的登录校验：除白名单外的所有接口都需要登录；</li>
 *     <li>基于注解的鉴权：{@code @SaCheckLogin}、{@code @SaCheckRole}、{@code @SaCheckPermission} 自动生效。</li>
 * </ul>
 *
 * @author 4dspace
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    /** 无需登录即可访问的白名单路径 */
    private static final String[] WHITE_LIST = {
            "/auth/login",
            "/auth/logout",
            "/auth/login-config",
            // 企业微信扫码登录：状态查询、二维码参数、回调、一次性凭证换取令牌
            "/auth/wecom/status",
            "/auth/wecom/qr-config",
            "/auth/wecom/callback",
            "/auth/wecom/exchange",
            // 文件签名预览：免登录，由签名与有效期保障安全
            "/files/*/view",
            // Swagger / OpenAPI 文档相关
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/doc.html",
            "/webjars/**",
            "/favicon.ico",
            "/error"
    };

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 注册 Sa-Token 拦截器，开启注解鉴权，并对非白名单路由做登录校验
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/**")
                .excludePathPatterns(WHITE_LIST);
    }
}
