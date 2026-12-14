package com.fourdspace.admin.scheduler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.entity.system.job.SysJob;
import com.fourdspace.admin.entity.system.job.SysJobLog;
import com.fourdspace.admin.mapper.system.job.SysJobLogMapper;
import com.fourdspace.admin.mapper.system.job.SysJobMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 动态调度器：任务增删改后取消并重排 {@link CronTrigger}，启停即时生效。
 *
 * <p>执行时重新读取任务配置，避免使用编辑前的快照；同一任务并发触发时跳过并记录日志。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicJobScheduler implements ApplicationRunner {
    public static final int RUN_SUCCESS = 1;
    public static final int RUN_FAILED = 0;
    public static final int RUN_SKIPPED = 2;
    private static final int MAX_LOG_LENGTH = 1000;
    private static final int MAX_STATE_LENGTH = 500;

    private final ThreadPoolTaskScheduler jobTaskScheduler;
    private final JobHandlerRegistry handlerRegistry;
    private final SysJobMapper jobMapper;
    private final SysJobLogMapper logMapper;
    private final Map<Long, ScheduledFuture<?>> scheduled = new ConcurrentHashMap<>();
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<SysJob> jobs = jobMapper.selectList(Wrappers.<SysJob>lambdaQuery().eq(SysJob::getStatus, 1));
            for (SysJob job : jobs) {
                try {
                    reschedule(job);
                } catch (RuntimeException e) {
                    log.warn("定时任务 {}（{}）加载失败：{}", job.getId(), job.getJobName(), e.getMessage());
                }
            }
            log.info("定时任务调度器已加载 {} 个启用任务", scheduled.size());
        } catch (RuntimeException e) {
            // 例如首次迁移前表不存在：不能因此阻断应用启动
            log.warn("定时任务初始化失败：{}", e.getMessage());
        }
    }

    /** 新增或修改任务后调用：先取消旧计划，启用状态再按当前 Cron 重排 */
    public synchronized void reschedule(SysJob job) {
        cancel(job.getId());
        if (!Integer.valueOf(1).equals(job.getStatus())) {
            return;
        }
        ScheduledFuture<?> future = jobTaskScheduler.schedule(
                () -> execute(job.getId(), false),
                new CronTrigger(job.getCronExpression()));
        if (future != null) {
            scheduled.put(job.getId(), future);
        }
    }

    public synchronized void cancel(long jobId) {
        ScheduledFuture<?> future = scheduled.remove(jobId);
        if (future != null) {
            future.cancel(false);
        }
    }

    /** 立即在调度线程执行一次，不受启停状态限制 */
    public void runOnce(long jobId) {
        jobTaskScheduler.execute(() -> execute(jobId, true));
    }

    public boolean isScheduled(long jobId) {
        return scheduled.containsKey(jobId);
    }

    @PreDestroy
    public synchronized void cancelAll() {
        for (ScheduledFuture<?> future : scheduled.values()) {
            future.cancel(false);
        }
        scheduled.clear();
    }

    private void execute(long jobId, boolean manual) {
        SysJob job = jobMapper.selectById(jobId);
        if (job == null) {
            cancel(jobId);
            return;
        }
        if (!manual && !Integer.valueOf(1).equals(job.getStatus())) {
            cancel(jobId);
            return;
        }
        if (!running.add(jobId)) {
            LocalDateTime now = LocalDateTime.now();
            saveLog(job, RUN_SKIPPED, "上次执行尚未结束，本次跳过", now, now);
            updateJobState(jobId, RUN_SKIPPED, "上次执行尚未结束，本次跳过", now);
            return;
        }
        LocalDateTime start = LocalDateTime.now();
        int status = RUN_SUCCESS;
        String message = "执行成功";
        try {
            ScheduledJobHandler handler = handlerRegistry.get(job.getHandlerKey());
            if (handler == null) {
                throw new IllegalStateException("执行器未注册：" + job.getHandlerKey());
            }
            handler.execute(job.getJobParams());
        } catch (Exception e) {
            status = RUN_FAILED;
            message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.warn("定时任务 {}（{}）执行失败", job.getId(), job.getJobName(), e);
        } finally {
            LocalDateTime end = LocalDateTime.now();
            saveLog(job, status, message, start, end);
            updateJobState(jobId, status, message, end);
            running.remove(jobId);
        }
    }

    private void saveLog(SysJob job, int status, String message, LocalDateTime start, LocalDateTime end) {
        try {
            SysJobLog logRow = new SysJobLog();
            logRow.setJobId(job.getId());
            logRow.setJobName(job.getJobName());
            logRow.setHandlerKey(job.getHandlerKey());
            logRow.setStatus(status);
            logRow.setMessage(truncate(message, MAX_LOG_LENGTH));
            logRow.setStartTime(start);
            logRow.setEndTime(end);
            logRow.setDurationMs(Duration.between(start, end).toMillis());
            logMapper.insert(logRow);
        } catch (RuntimeException e) {
            log.warn("定时任务 {} 执行日志写入失败：{}", job.getId(), e.getMessage());
        }
    }

    private void updateJobState(long jobId, int status, String message, LocalDateTime runTime) {
        try {
            jobMapper.update(null, Wrappers.<SysJob>lambdaUpdate()
                    .eq(SysJob::getId, jobId)
                    .set(SysJob::getLastRunTime, runTime)
                    .set(SysJob::getLastRunStatus, status)
                    .set(SysJob::getLastRunMessage, truncate(message, MAX_STATE_LENGTH)));
        } catch (RuntimeException e) {
            log.warn("定时任务 {} 最近执行状态回写失败：{}", jobId, e.getMessage());
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
