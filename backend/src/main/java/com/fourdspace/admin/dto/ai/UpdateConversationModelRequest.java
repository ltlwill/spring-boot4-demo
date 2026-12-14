package com.fourdspace.admin.dto.ai;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateConversationModelRequest(
        @NotNull(message = "请选择模型") @Positive(message = "模型不合法") Long modelId
) {}
