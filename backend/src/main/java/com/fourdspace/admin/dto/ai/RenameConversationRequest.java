package com.fourdspace.admin.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameConversationRequest(
        @NotBlank(message = "会话标题不能为空")
        @Size(max = 50, message = "会话标题不能超过50个字符") String title
) {}
