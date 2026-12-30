package com.fourdspace.admin.dto.system.online;

import java.time.LocalDateTime;

/**
 * 在线会话展示对象（不包含任何原始令牌）。
 *
 * @author 4dspace
 */
public record OnlineSessionVO(
        String sessionId,
        Long userId,
        String username,
        String nickname,
        String loginIp,
        String userAgent,
        LocalDateTime loginTime,
        LocalDateTime expireTime,
        Integer authType,
        boolean current,
        int sessionCount
) {
}
