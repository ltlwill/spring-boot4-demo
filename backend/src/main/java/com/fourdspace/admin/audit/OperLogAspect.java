package com.fourdspace.admin.audit;

import cn.dev33.satoken.stp.StpUtil;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.entity.system.log.SysOperLog;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import com.fourdspace.admin.service.system.config.SysConfigService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

/**
 * 操作日志切面：请求线程内采集上下文，记录成功/失败后原样返回或抛出。
 *
 * @author 4dspace
 */
@Aspect
@Component
@RequiredArgsConstructor
public class OperLogAspect {

    private final AuditLogRecorder recorder;
    private final AuditLogSanitizer sanitizer;
    private final ClientIpResolver clientIpResolver;
    private final SysUserMapper userMapper;
    private final SysConfigService configService;

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperLog operLog) throws Throwable {
        if (!configService.isOperLogEnabled()) {
            return joinPoint.proceed();
        }
        long start = System.currentTimeMillis();
        SysOperLog entry = buildEntry(joinPoint, operLog);
        Object result = null;
        Throwable failure = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable e) {
            failure = e;
            throw e;
        } finally {
            try {
                complete(entry, result, failure, start);
                recorder.recordOperLog(entry);
            } catch (Exception ignored) {
                // 日志记录失败不得影响业务结果
            }
        }
    }

    private SysOperLog buildEntry(ProceedingJoinPoint joinPoint, OperLog operLog) {
        SysOperLog entry = new SysOperLog();
        try {
            entry.setModule(operLog.module());
            entry.setAction(operLog.action());
            entry.setOperType(operLog.type().getCode());
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            entry.setMethod(signature.getDeclaringTypeName() + "." + signature.getName());
            entry.setRequestParams(sanitizer.serializeParams(
                    signature.getParameterNames(), joinPoint.getArgs()));
            fillUser(entry);
            HttpServletRequest request = recorder.currentRequest();
            if (request != null) {
                entry.setRequestMethod(request.getMethod());
                entry.setRequestUrl(request.getRequestURI());
                entry.setClientIp(clientIpResolver.resolveIp(request));
                entry.setUserAgent(clientIpResolver.resolveUserAgent(request));
            }
        } catch (Exception ignored) {
            // 保留已采集字段，继续执行业务
        }
        return entry;
    }

    private void fillUser(SysOperLog entry) {
        try {
            if (!StpUtil.isLogin()) {
                return;
            }
            long userId = StpUtil.getLoginIdAsLong();
            entry.setUserId(userId);
            SysUser user = userMapper.selectById(userId);
            if (user != null) {
                entry.setUsername(user.getUsername());
            }
        } catch (Exception ignored) {
            // 未登录或会话异常时保留空用户信息
        }
    }

    private void complete(SysOperLog entry, Object result, Throwable failure, long start) {
        entry.setDurationMs(Math.max(0, System.currentTimeMillis() - start));
        if (failure != null) {
            entry.setStatus(0);
            String message = failure instanceof BusinessException
                    ? failure.getMessage() : "系统内部错误，请稍后重试";
            entry.setErrorMessage(sanitizer.error(message));
            return;
        }
        if (result instanceof R<?> response) {
            boolean ok = response.getCode() == 200;
            entry.setStatus(ok ? 1 : 0);
            entry.setResponseMessage(sanitizer.message(response.getMessage()));
            if (!ok) {
                entry.setErrorMessage(sanitizer.error(response.getMessage()));
            }
            return;
        }
        entry.setStatus(1);
        entry.setResponseMessage(sanitizer.message("操作成功"));
    }
}
