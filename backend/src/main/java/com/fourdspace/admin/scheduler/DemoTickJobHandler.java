package com.fourdspace.admin.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 内置示例执行器：仅写一行日志并回显参数，用于验证新增/编辑 Cron 是否实时生效 */
@Slf4j
@Component
public class DemoTickJobHandler implements ScheduledJobHandler {
    @Override
    public String key() {
        return "demoTick";
    }

    @Override
    public String labelZh() {
        return "演示任务（写执行日志）";
    }

    @Override
    public String labelEn() {
        return "Demo task (writes a log line)";
    }

    @Override
    public void execute(String params) {
        log.info("演示定时任务执行，参数：{}", params);
    }
}
