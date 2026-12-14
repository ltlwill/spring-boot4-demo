package com.fourdspace.admin.service.system.job;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.common.util.CronUtils;
import com.fourdspace.admin.dto.system.job.JobHandlerVO;
import com.fourdspace.admin.dto.system.job.JobRequest;
import com.fourdspace.admin.entity.system.job.SysJob;
import com.fourdspace.admin.entity.system.job.SysJobLog;
import com.fourdspace.admin.mapper.system.job.SysJobLogMapper;
import com.fourdspace.admin.mapper.system.job.SysJobMapper;
import com.fourdspace.admin.scheduler.DynamicJobScheduler;
import com.fourdspace.admin.scheduler.JobHandlerRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;

@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysJobService {
    private final SysJobMapper jobMapper;
    private final SysJobLogMapper logMapper;
    private final JobHandlerRegistry handlerRegistry;
    private final DynamicJobScheduler scheduler;

    public IPage<SysJob> page(long current, long size, String jobName, Integer status) {
        if (current < 1 || size < 1 || size > 100 || (status != null && status != 0 && status != 1)) {
            throw new BusinessException("分页或状态参数不正确");
        }
        IPage<SysJob> page = jobMapper.selectPage(new Page<>(current, size), Wrappers.<SysJob>lambdaQuery()
                .like(StrUtil.isNotBlank(jobName), SysJob::getJobName, StrUtil.trim(jobName))
                .eq(status != null, SysJob::getStatus, status)
                .orderByDesc(SysJob::getId));
        LocalDateTime now = LocalDateTime.now();
        for (SysJob job : page.getRecords()) {
            if (Integer.valueOf(1).equals(job.getStatus())) {
                try {
                    job.setNextRunTime(CronUtils.next(job.getCronExpression(), now));
                } catch (RuntimeException ignored) {
                    // 历史脏数据不影响列表展示
                }
            }
        }
        return page;
    }

    public List<JobHandlerVO> handlers() {
        return handlerRegistry.options();
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean createJob(JobRequest request) {
        SysJob job = fromRequest(request);
        try {
            boolean created = jobMapper.insert(job) == 1;
            afterCommit(() -> scheduler.reschedule(job));
            return created;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("任务名称已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateJob(JobRequest request) {
        if (request.id() == null) {
            throw new BusinessException("任务 ID 不能为空");
        }
        SysJob existing = requireJob(request.id());
        SysJob job = fromRequest(request);
        try {
            checkChanged(jobMapper.update(null, Wrappers.<SysJob>lambdaUpdate()
                    .eq(SysJob::getId, existing.getId())
                    .set(SysJob::getJobName, job.getJobName())
                    .set(SysJob::getHandlerKey, job.getHandlerKey())
                    .set(SysJob::getCronExpression, job.getCronExpression())
                    .set(SysJob::getJobParams, job.getJobParams())
                    .set(SysJob::getStatus, job.getStatus())
                    .set(SysJob::getRemark, job.getRemark())
                    .set(SysJob::getUpdateTime, LocalDateTime.now())));
            afterCommit(() -> {
                SysJob updated = jobMapper.selectById(existing.getId());
                if (updated != null) {
                    scheduler.reschedule(updated);
                }
            });
            return true;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("任务名称已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeJob(long id) {
        requireJob(id);
        logMapper.delete(Wrappers.<SysJobLog>lambdaQuery().eq(SysJobLog::getJobId, id));
        checkChanged(jobMapper.deleteById(id));
        afterCommit(() -> scheduler.cancel(id));
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean setStatus(long id, int status) {
        if (status != 0 && status != 1) {
            throw new BusinessException("任务状态不正确");
        }
        requireJob(id);
        checkChanged(jobMapper.update(null, Wrappers.<SysJob>lambdaUpdate()
                .eq(SysJob::getId, id)
                .set(SysJob::getStatus, status)
                .set(SysJob::getUpdateTime, LocalDateTime.now())));
        afterCommit(() -> {
            SysJob updated = jobMapper.selectById(id);
            if (updated != null) {
                scheduler.reschedule(updated);
            }
        });
        return true;
    }

    public boolean runOnce(long id) {
        requireJob(id);
        scheduler.runOnce(id);
        return true;
    }

    public IPage<SysJobLog> logs(long id, long current, long size) {
        if (current < 1 || size < 1 || size > 100) {
            throw new BusinessException("分页参数不正确");
        }
        requireJob(id);
        return logMapper.selectPage(new Page<>(current, size), Wrappers.<SysJobLog>lambdaQuery()
                .eq(SysJobLog::getJobId, id)
                .orderByDesc(SysJobLog::getId));
    }

    private SysJob requireJob(long id) {
        SysJob job = jobMapper.selectById(id);
        if (job == null) {
            throw new BusinessException("任务不存在或已删除");
        }
        return job;
    }

    private SysJob fromRequest(JobRequest request) {
        String handlerKey = request.handlerKey().trim();
        if (!handlerRegistry.contains(handlerKey)) {
            throw new BusinessException("执行器不存在");
        }
        SysJob job = new SysJob();
        job.setId(request.id());
        job.setJobName(request.jobName().trim());
        job.setHandlerKey(handlerKey);
        job.setCronExpression(CronUtils.normalize(request.cronExpression()));
        job.setJobParams(blankToNull(request.jobParams()));
        job.setStatus(request.status());
        job.setRemark(StrUtil.trimToEmpty(request.remark()));
        return job;
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void checkChanged(int count) {
        if (count != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }
}
