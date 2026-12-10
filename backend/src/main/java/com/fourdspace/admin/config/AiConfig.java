package com.fourdspace.admin.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 模块线程资源：流式对话任务与 SSE 心跳。
 *
 * @author 4dspace
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean(name = "aiTaskExecutor")
    public ThreadPoolTaskExecutor aiTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ai-chat-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    @Bean(name = "aiHeartbeatScheduler", destroyMethod = "shutdownNow")
    public ScheduledExecutorService aiHeartbeatScheduler() {
        AtomicInteger index = new AtomicInteger();
        return Executors.newScheduledThreadPool(1, runnable -> {
            Thread thread = new Thread(runnable, "ai-heartbeat-" + index.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }
}
