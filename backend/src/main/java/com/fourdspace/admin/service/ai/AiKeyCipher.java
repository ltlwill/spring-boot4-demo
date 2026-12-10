package com.fourdspace.admin.service.ai;

import cn.hutool.core.util.StrUtil;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 模型 API Key 的 AES-256-GCM 加解密。
 *
 * <p>密钥取自环境变量 AI_SECRET_KEY（Base64 编码的 16/24/32 字节）。
 * 未配置密钥时禁止保存 API Key，避免以明文或弱密钥形式落库。</p>
 *
 * @author 4dspace
 */
@Slf4j
@Component
public class AiKeyCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public AiKeyCipher(AiProperties properties) {
        this.key = resolveKey(properties.getSecretKey());
        if (this.key == null) {
            log.warn("未配置有效的 AI_SECRET_KEY，模型 API Key 将无法保存（已保存的 API Key 也无法解密）");
        }
    }

    private static SecretKeySpec resolveKey(String secret) {
        if (StrUtil.isBlank(secret)) return null;
        try {
            byte[] decoded = Base64.getDecoder().decode(secret.trim());
            if (decoded.length != 16 && decoded.length != 24 && decoded.length != 32) return null;
            return new SecretKeySpec(decoded, "AES");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isEnabled() {
        return key != null;
    }

    public String encrypt(String plain) {
        if (key == null) {
            throw new BusinessException("未配置 AI_SECRET_KEY，无法保存 API Key");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(payload);
        } catch (Exception e) {
            throw new BusinessException("API Key 加密失败");
        }
    }

    public String decrypt(String cipherText) {
        if (key == null) {
            throw new BusinessException("未配置 AI_SECRET_KEY，无法读取 API Key");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(cipherText);
            if (payload.length <= IV_LENGTH) throw new IllegalArgumentException("payload too short");
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] decrypted = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BusinessException("API Key 解密失败，请在模型配置中重新保存密钥");
        }
    }

    /** 只保留末 4 位，用于页面回显 */
    public static String mask(String plain) {
        if (StrUtil.isBlank(plain)) return null;
        String value = plain.trim();
        if (value.length() <= 4) return "******";
        return "****" + value.substring(value.length() - 4);
    }
}
