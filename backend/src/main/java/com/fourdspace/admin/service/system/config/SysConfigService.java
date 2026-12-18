package com.fourdspace.admin.service.system.config;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.api.ResultCode;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.SysConfigConstants;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.AuditProperties;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 系统参数：提供进程内缓存的运行时读取与后台修改。
 *
 * <p>首版单实例本地缓存：修改后立即刷新当前实例缓存；多实例部署可后续补充短 TTL 或广播刷新。</p>
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysConfigService {

    private final SysConfigMapper configMapper;
    private final AuditProperties auditProperties;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public boolean isOperLogEnabled() {
        return getBoolean(SysConfigConstants.KEY_AUDIT_OPER_LOG_ENABLED,
                auditProperties.getOperLog().isEnabled());
    }

    public boolean isLoginLogEnabled() {
        return getBoolean(SysConfigConstants.KEY_AUDIT_LOGIN_LOG_ENABLED,
                auditProperties.getLoginLog().isEnabled());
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

    private String getValue(String key) {
        String cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                    .eq(SysConfig::getConfigKey, key)
                    .last("LIMIT 1"));
            if (config == null || config.getConfigValue() == null) {
                return null;
            }
            cache.put(key, config.getConfigValue());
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
        if (SysConfigConstants.VALUE_TYPE_BOOLEAN.equalsIgnoreCase(config.getValueType())) {
            if (SysConfigConstants.VALUE_TRUE.equalsIgnoreCase(normalized)) {
                return SysConfigConstants.VALUE_TRUE;
            }
            if (SysConfigConstants.VALUE_FALSE.equalsIgnoreCase(normalized)) {
                return SysConfigConstants.VALUE_FALSE;
            }
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "布尔配置值只能为 true 或 false");
        }
        if (normalized.length() > 500) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "配置值不能超过500个字符");
        }
        return normalized;
    }

    private Long currentUserId() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void cacheAfterCommit(String key, String value) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.put(key, value);
                }
            });
            return;
        }
        cache.put(key, value);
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
