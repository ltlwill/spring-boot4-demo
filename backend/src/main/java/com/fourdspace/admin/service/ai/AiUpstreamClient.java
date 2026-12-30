package com.fourdspace.admin.service.ai;

import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * OpenAI 兼容协议的流式对话客户端（/chat/completions, stream=true）。
 *
 * <p>使用 JDK HttpClient 读取上游 SSE，逐段回调增量内容；
 * 支持调用方主动取消（关闭上游流）。</p>
 *
 * @author 4dspace
 */
@Slf4j
@Component
public class AiUpstreamClient {

    private static final int MAX_ERROR_BODY = 500;

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiUpstreamClient(AiProperties properties) {
        this.properties = properties;
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                .build();
    }

    public record ChatTurn(String role, String content) {}

    /** 主动取消（客户端断开或用户点击停止）时抛出 */
    public static class CancelledException extends RuntimeException {
        public CancelledException() {
            super("stream cancelled");
        }
    }

    /**
     * 发起流式对话。
     *
     * @param onDelta   增量内容回调
     * @param cancelled 取消标记，返回 true 时中断读取
     * @param onOpen    上游流打开回调，供调用方在取消时关闭流
     */
    public void stream(String baseUrl,
                       String apiKey,
                       String modelCode,
                       List<ChatTurn> messages,
                       int timeoutSeconds,
                       Consumer<String> onDelta,
                       BooleanSupplier cancelled,
                       Consumer<Closeable> onOpen) {
        stream(baseUrl, apiKey, modelCode, messages, timeoutSeconds, onDelta, cancelled, onOpen, null);
    }

    /**
     * 发起流式对话，并在上游返回 usage 时回调 token 用量。
     *
     * @param onUsage token 用量回调（promptTokens, completionTokens），可为 null
     */
    public void stream(String baseUrl,
                       String apiKey,
                       String modelCode,
                       List<ChatTurn> messages,
                       int timeoutSeconds,
                       Consumer<String> onDelta,
                       BooleanSupplier cancelled,
                       Consumer<Closeable> onOpen,
                       BiConsumer<Integer, Integer> onUsage) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(completionsUrl(baseUrl)))
                .timeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(buildBody(modelCode, messages), StandardCharsets.UTF_8));
        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("Authorization", "Bearer " + apiKey);
        }
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new BusinessException("连接模型服务失败：" + rootMessage(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancelledException();
        }
        if (response.statusCode() != 200) {
            String detail = readErrorBody(response.body());
            throw new BusinessException("模型服务返回 " + response.statusCode() + "：" + detail);
        }
        try (InputStream body = response.body();
             BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            onOpen.accept(body);
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelled.getAsBoolean()) throw new CancelledException();
                String trimmed = line.trim();
                if (!trimmed.startsWith("data:")) continue;
                String data = trimmed.substring(5).trim();
                if (data.isEmpty()) continue;
                if ("[DONE]".equals(data)) break;
                JsonNode node;
                try {
                    node = objectMapper.readTree(data);
                } catch (JacksonException e) {
                    continue;
                }
                if (node.has("error")) {
                    String message = node.path("error").path("message").asText("未知错误");
                    throw new BusinessException("模型服务错误：" + message);
                }
                JsonNode usage = node.get("usage");
                if (onUsage != null && usage != null && usage.isObject()) {
                    JsonNode prompt = usage.get("prompt_tokens");
                    JsonNode completion = usage.get("completion_tokens");
                    if (prompt != null && prompt.isNumber() && completion != null && completion.isNumber()) {
                        onUsage.accept(prompt.asInt(), completion.asInt());
                    }
                }
                JsonNode delta = node.path("choices").path(0).path("delta").path("content");
                if (!delta.isMissingNode() && !delta.isNull()) {
                    String text = delta.asText();
                    if (!text.isEmpty()) onDelta.accept(text);
                }
            }
        } catch (BusinessException | CancelledException e) {
            throw e;
        } catch (IOException e) {
            if (cancelled.getAsBoolean()) throw new CancelledException();
            throw new BusinessException("读取模型响应失败：" + rootMessage(e));
        }
    }

    private String buildBody(String modelCode, List<ChatTurn> messages) {
        try {
            var root = objectMapper.createObjectNode();
            root.put("model", modelCode);
            root.put("stream", true);
            if (properties.isIncludeUsage()) {
                root.putObject("stream_options").put("include_usage", true);
            }
            var array = root.putArray("messages");
            for (ChatTurn turn : messages) {
                array.addObject().put("role", turn.role()).put("content", turn.content());
            }
            return objectMapper.writeValueAsString(root);
        } catch (JacksonException e) {
            throw new BusinessException("组装模型请求失败");
        }
    }

    static String completionsUrl(String baseUrl) {
        String base = baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.endsWith("/chat/completions")) return base;
        return base + "/chat/completions";
    }

    private String readErrorBody(InputStream body) {
        try (InputStream in = body) {
            byte[] bytes = in.readNBytes(MAX_ERROR_BODY);
            String text = new String(bytes, StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) return "无响应内容";
            try {
                JsonNode node = objectMapper.readTree(text);
                String message = node.path("error").path("message").asText("");
                if (!message.isEmpty()) return message;
            } catch (JacksonException ignored) {
                // 非 JSON 错误体按原文截断返回
            }
            return text;
        } catch (IOException e) {
            return "无响应内容";
        }
    }

    static String rootMessage(Throwable e) {
        Throwable current = e;
        while (current.getCause() != null && current.getCause() != current) current = current.getCause();
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }
}
