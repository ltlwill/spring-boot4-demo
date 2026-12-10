package com.fourdspace.admin.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "会话列表项")
public record ConversationVO(
        Long id,
        String title,
        Long modelId,
        LocalDateTime lastMessageTime,
        LocalDateTime createTime
) {}
