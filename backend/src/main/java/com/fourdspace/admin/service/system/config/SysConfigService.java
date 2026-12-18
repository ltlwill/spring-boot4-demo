package com.fourdspace.admin.service.system.config;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.api.ResultCode;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.SysConfigConstants;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.common.storage.FileProperties;
import com.fourdspace.admin.config.AuditProperties;
import com.fourdspace.admin.config.AuthProperties;
import com.fourdspace.admin.dto.system.config.SysConfigVO;
import com.fourdspace.admin.entity.system.config.SysConfig;
import com.fourdspace.admin.mapper.system.config.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 系统参数：提供进程内缓存的运行时读取与后台修改。
 *
 * <p>首版单实例本地缓存（30 秒 TTL）：修改后在事务提交时立即刷新当前实例缓存；
 * 其他读取方在 TTL 过期后自动回源，缺省或异常时回退配置文件默认值。</p>
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysConfigService {

    private static final Pattern EXT_PATTERN = Pattern.compile("^[a-z0-9]{1,16}$");
    private static final Pattern INTEGER_PATTERN = Pattern.compile("^-?\\d{1,9}$");

    private final SysConfigMapper configMapper;
    private final AuditProperties auditProperties;
    private final AuthProperties authProperties;
    private final FileProperties fileProperties;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private record CacheEntry(String value, long expiresAt) {
        boolean expired(long now) {
            return now >= expiresAt;
        }
    }

    public boolean isOperLogEnabled() {
        return getBoolean(SysConfigConstants.KEY_AUDIT_OPER_LOG_ENABLED,
                auditProperties.getOperLog().isEnabled());
    }

    public boolean isLoginLogEnabled() {
        return getBoolean(SysConfigConstants.KEY_AUDIT_LOGIN_LOG_ENABLED,
                auditProperties.getLoginLog().isEnabled());
    }

    public int getAutoLoginDays() {
        return getInt(SysConfigConstants.KEY_AUTH_AUTO_LOGIN_DAYS,
                authProperties.getAutoLoginDays(),
                SysConfigConstants.MIN_AUTO_LOGIN_DAYS,
                SysConfigConstants.MAX_AUTO_LOGIN_DAYS);
    }

    public long getAutoLoginSeconds() {
        return getAutoLoginDays() * 86400L;
    }

    public int getLoginMaxFailCount() {
        return getInt(SysConfigConstants.KEY_AUTH_LOGIN_MAX_FAIL_COUNT,
                authProperties.getMaxFailCount(),
                SysConfigConstants.MIN_LOGIN_MAX_FAIL_COUNT,
                SysConfigConstants.MAX_LOGIN_MAX_FAIL_COUNT);
    }

    public int getLoginLockMinutes() {
        return getInt(SysConfigConstants.KEY_AUTH_LOGIN_LOCK_MINUTES,
                authProperties.getLockMinutes(),
                SysConfigConstants.MIN_LOGIN_LOCK_MINUTES,
                SysConfigConstants.MAX_LOGIN_LOCK_MINUTES);
    }

    public int getPasswordMinLength() {
        return getInt(SysConfigConstants.KEY_AUTH_PASSWORD_MIN_LENGTH,
                authProperties.getPasswordMinLength(),
                SysConfigConstants.MIN_PASSWORD_MIN_LENGTH,
                SysConfigConstants.MAX_PASSWORD_MIN_LENGTH);
    }

    /**
     * 单文件上传上限（字节）：优先取系统参数（MB），未配置或异常回退 FileProperties 原值。
     */
    public long getUploadMaxSizeBytes() {
        Integer mb = readConfiguredInt(SysConfigConstants.KEY_FILE_UPLOAD_MAX_SIZE,
                SysConfigConstants.MIN_UPLOAD_MAX_SIZE_MB, SysConfigConstants.MAX_UPLOAD_MAX_SIZE_MB);
        if (mb != null) {
            return mb * 1024L * 1024L;
        }
        return fileProperties.getMaxSize().toBytes();
    }

    /**
     * 允许上传的扩展名（小写、去重）：未配置或异常回退 FileProperties。
     */
    public List<String> getAllowedExts() {
        String configured = getValue(SysConfigConstants.KEY_FILE_UPLOAD_ALLOWED_EXTS);
        if (configured != null) {
            List<String> parsed = parseExts(configured, false);
            if (!parsed.isEmpty()) {
                return parsed;
            }
        }
        return fallbackAllowedExts();
    }

    public List<SysConfigVO> list(String group) {
        String normalizedGroup = StrUtil.trimToNull(group);
        List<SysConfig> configs = configMapper.selectList(Wrappers.<SysConfig>lambdaQuery()
                .eq(normalizedGroup != null, SysConfig::getConfigGroup, normalizedGroup)
                .orderByAsc(SysConfig::getSortOrder)
                .orderByAsc(SysConfig::getId));
        return configs.stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public SysConfigVO update(String key, String configValue) {
        String normalizedKey = StrUtil.trimToNull(key);
        if (normalizedKey == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "配置键不能为空");
        }
        SysConfig existing = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, normalizedKey));
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "配置项不存在");
        }
        String normalizedValue = normalizeValue(existing, configValue);
        Long operatorId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        int updated = configMapper.update(null, Wrappers.<SysConfig>lambdaUpdate()
                .eq(SysConfig::getId, existing.getId())
                .set(SysConfig::getConfigValue, normalizedValue)
                .set(SysConfig::getUpdateBy, operatorId)
                .set(SysConfig::getUpdateTime, now));
        if (updated != 1) {
            throw new BusinessException("系统配置修改失败，请稍后重试");
        }
        cacheAfterCommit(normalizedKey, normalizedValue);
        existing.setConfigValue(normalizedValue);
        existing.setUpdateBy(operatorId);
        existing.setUpdateTime(now);
        return toVO(existing);
    }

    public void refreshCache() {
        cache.clear();
    }

    private boolean getBoolean(String key, boolean defaultValue) {
        String value = getValue(key);
        if (value == null) {
            return defaultValue;
        }
        String normalized = value.trim();
        if (SysConfigConstants.VALUE_TRUE.equalsIgnoreCase(normalized)) {
            return true;
        }
        if (SysConfigConstants.VALUE_FALSE.equalsIgnoreCase(normalized)) {
            return false;
        }
        return defaultValue;
    }

    private int getInt(String key, int defaultValue, int min, int max) {
        int safeDefault = Math.max(min, Math.min(max, defaultValue));
        Integer configured = readConfiguredInt(key, min, max);
        return configured == null ? safeDefault : configured;
    }

    private Integer readConfiguredInt(String key, int min, int max) {
        String value = getValue(key);
        if (value == null) {
            return null;
        }
        Integer parsed = parseInt(value.trim());
        if (parsed == null || parsed < min || parsed > max) {
            return null;
        }
        return parsed;
    }

    private String getValue(String key) {
        long now = System.currentTimeMillis();
        CacheEntry entry = cache.get(key);
        if (entry != null && !entry.expired(now)) {
            return entry.value();
        }
        try {
            SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                    .eq(SysConfig::getConfigKey, key)
                    .last("LIMIT 1"));
            if (config == null || config.getConfigValue() == null) {
                cache.remove(key);
                return null;
            }
            long expiresAt = now + SysConfigConstants.CACHE_TTL_MILLIS;
            cache.put(key, new CacheEntry(config.getConfigValue(), expiresAt));
            return config.getConfigValue();
        } catch (Exception e) {
            log.warn("读取系统配置 [{}] 失败，回退默认值: {}", key, e.getMessage());
            return null;
        }
    }

    private String normalizeValue(SysConfig config, String configValue) {
        String normalized = StrUtil.trimToNull(configValue);
        if (normalized == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "配置值不能为空");
        }
        String valueType = StrUtil.blankToDefault(config.getValueType(), SysConfigConstants.VALUE_TYPE_STRING);
        if (SysConfigConstants.VALUE_TYPE_BOOLEAN.equalsIgnoreCase(valueType)) {
            if (SysConfigConstants.VALUE_TRUE.equalsIgnoreCase(normalized)) {
                return SysConfigConstants.VALUE_TRUE;
            }
            if (SysConfigConstants.VALUE_FALSE.equalsIgnoreCase(normalized)) {
                return SysConfigConstants.VALUE_FALSE;
            }
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "布尔配置值只能为 true 或 false");
        }
        if (SysConfigConstants.VALUE_TYPE_NUMBER.equalsIgnoreCase(valueType)) {
            return normalizeNumber(config.getConfigKey(), normalized);
        }
        if (SysConfigConstants.KEY_FILE_UPLOAD_ALLOWED_EXTS.equals(config.getConfigKey())) {
            return normalizeAllowedExts(normalized);
        }
        if (normalized.length() > SysConfigConstants.MAX_STRING_VALUE_LENGTH) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "配置值不能超过500个字符");
        }
        return normalized;
    }

    private String normalizeNumber(String configKey, String normalized) {
        Integer parsed = parseInt(normalized);
        if (parsed == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "数值配置值必须为整数");
        }
        if (SysConfigConstants.KEY_FILE_UPLOAD_MAX_SIZE.equals(configKey)) {
            requireRange(parsed, SysConfigConstants.MIN_UPLOAD_MAX_SIZE_MB,
                    SysConfigConstants.MAX_UPLOAD_MAX_SIZE_MB, "单文件大小上限必须在 1 到 100 MB 之间");
        } else if (SysConfigConstants.KEY_AUTH_AUTO_LOGIN_DAYS.equals(configKey)) {
            requireRange(parsed, SysConfigConstants.MIN_AUTO_LOGIN_DAYS,
                    SysConfigConstants.MAX_AUTO_LOGIN_DAYS, "自动登录天数必须在 1 到 365 之间");
        } else if (SysConfigConstants.KEY_AUTH_LOGIN_MAX_FAIL_COUNT.equals(configKey)) {
            requireRange(parsed, SysConfigConstants.MIN_LOGIN_MAX_FAIL_COUNT,
                    SysConfigConstants.MAX_LOGIN_MAX_FAIL_COUNT, "登录失败次数上限必须在 0 到 100 之间");
        } else if (SysConfigConstants.KEY_AUTH_LOGIN_LOCK_MINUTES.equals(configKey)) {
            requireRange(parsed, SysConfigConstants.MIN_LOGIN_LOCK_MINUTES,
                    SysConfigConstants.MAX_LOGIN_LOCK_MINUTES, "账号锁定时长必须在 1 到 1440 分钟之间");
        } else if (SysConfigConstants.KEY_AUTH_PASSWORD_MIN_LENGTH.equals(configKey)) {
            requireRange(parsed, SysConfigConstants.MIN_PASSWORD_MIN_LENGTH,
                    SysConfigConstants.MAX_PASSWORD_MIN_LENGTH, "密码最小长度必须在 6 到 64 之间");
        }
        return String.valueOf(parsed);
    }

    private String normalizeAllowedExts(String normalized) {
        List<String> exts = parseExts(normalized, true);
        if (exts.isEmpty()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "允许上传的扩展名不能为空");
        }
        String joined = String.join(",", exts);
        if (joined.length() > SysConfigConstants.MAX_STRING_VALUE_LENGTH) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "配置值不能超过500个字符");
        }
        return joined;
    }

    private List<String> parseExts(String raw, boolean strict) {
        Set<String> result = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String ext = part.trim().toLowerCase(Locale.ROOT);
            if (ext.isEmpty()) {
                continue;
            }
            if (!EXT_PATTERN.matcher(ext).matches()) {
                if (strict) {
                    throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(),
                            "扩展名格式不正确：" + part.trim() + "（仅支持字母和数字，1-16 位）");
                }
                continue;
            }
            result.add(ext);
        }
        return new ArrayList<>(result);
    }

    private List<String> fallbackAllowedExts() {
        List<String> configured = fileProperties.getAllowedExts();
        if (configured == null || configured.isEmpty()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String item : configured) {
            if (item == null) {
                continue;
            }
            String ext = item.trim().toLowerCase(Locale.ROOT);
            if (!ext.isEmpty() && EXT_PATTERN.matcher(ext).matches()) {
                result.add(ext);
            }
        }
        return new ArrayList<>(result);
    }

    private void requireRange(int value, int min, int max, String message) {
        if (value < min || value > max) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), message);
        }
    }

    private Integer parseInt(String value) {
        if (value == null || !INTEGER_PATTERN.matcher(value).matches()) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long currentUserId() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void cacheAfterCommit(String key, String value) {
        long expiresAt = System.currentTimeMillis() + SysConfigConstants.CACHE_TTL_MILLIS;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.put(key, new CacheEntry(value, expiresAt));
                }
            });
            return;
        }
        cache.put(key, new CacheEntry(value, expiresAt));
    }

    private SysConfigVO toVO(SysConfig config) {
        return new SysConfigVO(
                config.getId(),
                config.getConfigKey(),
                config.getConfigValue(),
                config.getValueType(),
                config.getConfigGroup(),
                config.getConfigName(),
                config.getConfigNameEn(),
                config.getDescription(),
                config.getDescriptionEn(),
                config.getSortOrder(),
                config.getUpdateBy(),
                config.getUpdateTime());
    }
}
