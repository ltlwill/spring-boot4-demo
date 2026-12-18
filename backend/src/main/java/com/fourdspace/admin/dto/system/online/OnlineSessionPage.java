package com.fourdspace.admin.dto.system.online;

import java.util.List;

/**
 * 在线会话分页结果。
 *
 * @author 4dspace
 */
public record OnlineSessionPage(
        long current,
        long size,
        long total,
        long pages,
        List<OnlineSessionVO> records
) {
}
