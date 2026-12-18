package com.fourdspace.admin.scheduler;

import com.fourdspace.admin.config.AuditProperties;
import com.fourdspace.admin.service.system.log.SysLoginLogService;
import com.fourdspace.admin.service.system.log.SysOperLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuditLogCleanJobHandler implements ScheduledJobHandler {

    private final AuditProperties auditProperties;
    private final SysOperLogService operLogService;
    private final SysLoginLogService loginLogService;

    @Override
    public String key() {
        return "auditLogClean";
    }

    @Override
    public String labelZh() {
        return "清理过期审计日志";
    }

    @Override
    public String labelEn() {
        return "Clean expired audit logs";
    }

    @Override
    public void execute(String params) {
        LocalDateTime before = LocalDateTime.now().minusDays(auditProperties.getRetentionDays());
        int operDeleted = operLogService.cleanBefore(before);
        int loginDeleted = loginLogService.cleanBefore(before);
        log.info("清理过期审计日志完成，截止时间: {}，操作日志删除: {}，登录日志删除: {}",
                before, operDeleted, loginDeleted);
    }
}
