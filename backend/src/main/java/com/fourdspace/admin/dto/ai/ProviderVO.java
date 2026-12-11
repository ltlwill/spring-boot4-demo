package com.fourdspace.admin.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "供应商管理视图")
public record ProviderVO(
        Long id,
        String providerCode,
        String providerName,
        String logoUrl,
        String baseUrl,
        String apiKeyMasked,
        boolean hasApiKey,
        Integer enabled,
        Integer sortOrder,
        String remark,
        long modelCount,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {}
