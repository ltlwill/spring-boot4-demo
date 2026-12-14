package com.fourdspace.admin.scheduler;

/**
 * 定时任务执行器白名单。实现类声明为 Spring Bean 后自动出现在前端下拉中。
 *
 * <p>执行发生在调度线程，没有 Sa-Token 请求上下文，禁止依赖当前登录用户；
 * 如需访问数据库，使用主数据源即可。</p>
 */
public interface ScheduledJobHandler {
    /** 唯一标识，保存到 sys_job.handler_key */
    String key();

    String labelZh();

    String labelEn();

    /** 参数为 sys_job.job_params 原文，可能为 null */
    void execute(String params) throws Exception;
}
