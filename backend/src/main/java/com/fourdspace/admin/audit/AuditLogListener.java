package com.fourdspace.admin.audit;

import com.fourdspace.admin.common.constant.AuditConstants;
import com.fourdspace.admin.mapper.system.log.SysLoginLogMapper;
import com.fourdspace.admin.mapper.system.log.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 审计日志异步落库监听器，任何异常都不得影响主业务。
 *
 * @author 4dspace
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditLogListener {

    private final SysOperLogMapper operLogMapper;
    private final SysLoginLogMapper loginLogMapper;

    @Async(AuditConstants.AUDIT_LOG_EXECUTOR)
    @EventListener
    public void onOperLog(OperLogEvent event) {
        try {
            operLogMapper.insert(event.log());
        } catch (Exception e) {
            log.warn("写入操作日志失败: {} - {}", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    @Async(AuditConstants.AUDIT_LOG_EXECUTOR)
    @EventListener
    public void onLoginLog(LoginLogEvent event) {
        try {
            loginLogMapper.insert(event.log());
        } catch (Exception e) {
            log.warn("写入登录日志失败: {} - {}", e.getClass().getSimpleName(), e.getMessage());
        }
    }
}
