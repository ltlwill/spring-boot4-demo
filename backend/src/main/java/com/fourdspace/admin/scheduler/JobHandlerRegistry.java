package com.fourdspace.admin.scheduler;

import com.fourdspace.admin.dto.system.job.JobHandlerVO;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JobHandlerRegistry {
    private final Map<String, ScheduledJobHandler> handlers;

    public JobHandlerRegistry(List<ScheduledJobHandler> beans) {
        Map<String, ScheduledJobHandler> registered = new LinkedHashMap<>();
        for (ScheduledJobHandler handler : beans) {
            if (registered.putIfAbsent(handler.key(), handler) != null) {
                throw new IllegalStateException("重复的定时任务执行器标识: " + handler.key());
            }
        }
        this.handlers = Map.copyOf(registered);
    }

    public ScheduledJobHandler get(String key) {
        return handlers.get(key);
    }

    public boolean contains(String key) {
        return handlers.containsKey(key);
    }

    public List<JobHandlerVO> options() {
        return handlers.values().stream()
                .map(handler -> new JobHandlerVO(handler.key(), handler.labelZh(), handler.labelEn()))
                .sorted(Comparator.comparing(JobHandlerVO::value))
                .toList();
    }
}
