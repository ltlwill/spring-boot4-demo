package com.fourdspace.admin.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @Positive Long conversationId,
        @NotNull(message = "请选择模型") @Positive Long modelId,
        @NotBlank(message = "消息内容不能为空")
        @Size(max = 8000, message = "单条消息不能超过8000个字符") String content
) {}
