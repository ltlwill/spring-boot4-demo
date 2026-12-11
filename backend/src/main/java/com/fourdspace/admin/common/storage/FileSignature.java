package com.fourdspace.admin.common.storage;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * 文件预览链接签名：HMAC-SHA256(id:exp)。
 *
 * @author 4dspace
 */
@Component
public class FileSignature {

    private final byte[] secret;

    public FileSignature(FileProperties properties) {
        if (StrUtil.isBlank(properties.getSignSecret())) {
            this.secret = new byte[32];
            new SecureRandom().nextBytes(this.secret);
        } else {
            this.secret = properties.getSignSecret().getBytes(StandardCharsets.UTF_8);
        }
    }

    public String sign(long id, long exp) {
        return SecureUtil.hmacSha256(secret).digestHex(id + ":" + exp);
    }

    public boolean verify(long id, long exp, String sig) {
        if (StrUtil.isBlank(sig) || exp < System.currentTimeMillis() / 1000) {
            return false;
        }
        byte[] expected = sign(id, exp).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = sig.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }
}
