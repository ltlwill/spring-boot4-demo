package com.fourdspace.admin.audit;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fourdspace.admin.config.AuditProperties;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.Part;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.security.Principal;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * 审计日志脱敏、截断与特殊参数过滤。
 *
 * @author 4dspace
 */
@Component
@RequiredArgsConstructor
public class AuditLogSanitizer {

    public static final String MASK = "******";

    private final AuditProperties properties;

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

    public String serializeParams(String[] names, Object[] values) {
        if (values == null || values.length == 0) {
            return null;
        }
        ObjectNode root = MAPPER.createObjectNode();
        for (int i = 0; i < values.length; i++) {
            Object value = values[i];
            if (skip(value)) {
                continue;
            }
            String name = names != null && i < names.length && StrUtil.isNotBlank(names[i])
                    ? names[i] : "arg" + i;
            if (value == null) {
                root.putNull(name);
                continue;
            }
            try {
                JsonNode node = MAPPER.valueToTree(value);
                root.set(name, mask(name, node));
            } catch (Exception e) {
                root.put(name, "[不支持序列化的参数]");
            }
        }
        if (root.isEmpty()) {
            return null;
        }
        return truncate(root.toString(), properties.getMaxParamLength());
    }

    private boolean skip(Object value) {
        return value instanceof ServletRequest
                || value instanceof ServletResponse
                || value instanceof MultipartFile
                || value instanceof Part
                || value instanceof InputStream
                || value instanceof OutputStream
                || value instanceof Reader
                || value instanceof Writer
                || value instanceof BindingResult
                || value instanceof Principal
                || value instanceof HttpSession
                || value instanceof SseEmitter;
    }

    private JsonNode mask(String fieldName, JsonNode node) {
        if (fieldName != null && isSensitiveName(fieldName)) {
            return MAPPER.getNodeFactory().textNode(MASK);
        }
        if (node == null || node.isNull() || node.isValueNode()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode masked = MAPPER.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                masked.set(entry.getKey(), mask(entry.getKey(), entry.getValue()));
            }
            return masked;
        }
        if (node.isArray()) {
            ArrayNode masked = MAPPER.createArrayNode();
            for (JsonNode item : node) {
                masked.add(mask(null, item));
            }
            return masked;
        }
        return node;
    }

    static boolean isSensitiveName(String rawName) {
        String name = rawName.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
        return name.contains("password")
                || name.contains("passwd")
                || name.contains("secret")
                || name.contains("token")
                || name.contains("apikey")
                || name.contains("authorization")
                || name.contains("credential")
                || name.contains("cookie")
                || name.contains("ticket")
                || name.equals("code")
                || name.endsWith("signature")
                || name.equals("sig");
    }

    public String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        int max = Math.max(1, maxLength);
        return value.length() <= max ? value : value.substring(0, max);
    }

    public String message(String value) {
        return truncate(value, properties.getMaxMessageLength());
    }

    public String error(String value) {
        return truncate(value, properties.getMaxErrorLength());
    }
}
