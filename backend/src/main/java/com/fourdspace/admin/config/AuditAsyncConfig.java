package com.fourdspace.admin.config;

import com.fourdspace.admin.common.constant.AuditConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 审计日志异步落库线程池：有界队列，队列满时丢弃并告警，不阻塞业务线程。
 *
 * @author 4dspace
 */
@Slf4j
@Configuration
@EnableAsync
public class AuditAsyncConfig {

    @Bean(name = AuditConstants.AUDIT_LOG_EXECUTOR)
    public ThreadPoolTaskExecutor auditLogExecutor(AuditProperties properties) {
        AuditProperties.Async async = properties.getAsync();
        int core = Math.max(1, async.getCorePoolSize());
        int max = Math.max(core, async.getMaxPoolSize());
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(core);
        executor.setMaxPoolSize(max);
        executor.setQueueCapacity(Math.max(1, async.getQueueCapacity()));
        executor.setThreadNamePrefix("audit-log-");
        executor.setRejectedExecutionHandler(rejectHandler());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(Math.max(1, async.getAwaitTerminationSeconds()));
        executor.initialize();
        return executor;
    }

    private RejectedExecutionHandler rejectHandler() {
        AtomicLong rejected = new AtomicLong();
        return (task, pool) -> {
            long total = rejected.incrementAndGet();
            if (total == 1 || total % 100 == 0) {
                log.warn("审计日志异步队列已满，已丢弃任务（累计 {} 次）", total);
            }
        };
    }
}
