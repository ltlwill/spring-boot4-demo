package com.fourdspace.admin.audit;

import com.fourdspace.admin.entity.system.log.SysLoginLog;

public record LoginLogEvent(SysLoginLog log) {
}
