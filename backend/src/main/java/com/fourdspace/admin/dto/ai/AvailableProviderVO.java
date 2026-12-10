package com.fourdspace.admin.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "对话页可用的供应商与模型")
public record AvailableProviderVO(
        Long id,
        String providerName,
        List<AvailableModelVO> models
) {
    public record AvailableModelVO(Long id, String modelCode, String displayName) {}
}
