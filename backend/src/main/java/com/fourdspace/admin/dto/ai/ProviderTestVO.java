package com.fourdspace.admin.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "连接测试结果")
public record ProviderTestVO(boolean ok, long latencyMs, String message) {}
