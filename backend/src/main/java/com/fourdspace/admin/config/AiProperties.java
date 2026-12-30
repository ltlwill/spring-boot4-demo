package com.fourdspace.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 模块配置。
 *
 * @author 4dspace
 */
@Data
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    /** API Key 加密密钥：Base64 编码的 16/24/32 字节，生产环境通过 AI_SECRET_KEY 注入 */
    private String secretKey = "";

    /** 上游连接超时（秒） */
    private int connectTimeoutSeconds = 10;

    /** 上游请求超时（秒） */
    private int requestTimeoutSeconds = 300;

    /** 组装上下文时携带的历史消息条数（不含系统提示词） */
    private int contextMessages = 20;

    /** 全局系统提示词，为空则不注入 */
    private String systemPrompt = "";

    /** 是否请求上游在流末尾返回 token 用量（stream_options.include_usage） */
    private boolean includeUsage = true;
}
