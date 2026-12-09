package com.fourdspace.admin.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI 文档配置（基于 springdoc-openapi）。
 *
 * <p>访问地址：</p>
 * <ul>
 *     <li>Swagger UI: /swagger-ui.html</li>
 *     <li>OpenAPI JSON: /v3/api-docs</li>
 * </ul>
 *
 * <p>已声明 Sa-Token 的 token 请求头，方便在文档界面直接携带令牌调试受保护接口。</p>
 *
 * @author 4dspace
 */
@Configuration
public class OpenApiConfig {

    /** Sa-Token 默认请求头名称，与 application.yaml 中 sa-token.token-name 保持一致 */
    private static final String TOKEN_HEADER = "satoken";

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Spring Boot 4 后端服务 API")
                        .version("1.0.0")
                        .description("基于 Spring Boot 4.1.1 + MyBatis-Plus 多数据源 + Redis + Sa-Token + Swagger 的后端服务接口文档")
                        .contact(new Contact().name("example").email("dev@example.com"))
                        .license(new License().name("Apache 2.0")))
                // 定义一个 API Key 类型的安全方案，token 通过请求头传递
                .components(new Components().addSecuritySchemes(TOKEN_HEADER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name(TOKEN_HEADER)))
                // 全局应用该安全方案
                .addSecurityItem(new SecurityRequirement().addList(TOKEN_HEADER));
    }
}
