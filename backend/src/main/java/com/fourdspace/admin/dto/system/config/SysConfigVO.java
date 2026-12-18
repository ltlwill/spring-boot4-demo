package com.fourdspace.admin.dto.system.config;

import java.time.LocalDateTime;

public record SysConfigVO(
        Long id,
        String configKey,
        String configValue,
        String valueType,
        String configGroup,
        String configName,
        String configNameEn,
        String description,
        String descriptionEn,
        Integer sortOrder,
        Long updateBy,
        LocalDateTime updateTime
) {
}
