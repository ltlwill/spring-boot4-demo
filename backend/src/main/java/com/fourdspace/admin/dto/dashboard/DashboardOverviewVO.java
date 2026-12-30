package com.fourdspace.admin.dto.dashboard;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 仪表盘概览数据：用户、在线、任务、AI 调用与最近异常。
 */
public record DashboardOverviewVO(
        long userTotal,
        long userNew7d,
        List<DailyValue> userTrend,
        long onlineUsers,
        TaskStat task,
        AiStat ai,
        List<AiUserUsage> aiTopUsers,
        List<Anomaly> recentAnomalies,
        long anomalyCount,
        LocalDateTime generatedAt
) {

    public record DailyValue(String date, long value) {}

    public record TaskStat(long total,
                           long success,
                           long failed,
                           long skipped,
                           Double successRate,
                           Double avgDurationMs,
                           List<TaskDaily> trend) {}

    public record TaskDaily(String date, long success, long failed, long skipped) {}

    public record AiStat(long calls,
                         long success,
                         long failed,
                         long interrupted,
                         long promptTokens,
                         long completionTokens,
                         Double avgLatencyMs,
                         List<AiDaily> trend) {}

    public record AiDaily(String date, long calls, long failed, long promptTokens, long completionTokens) {}

    public record AiUserUsage(Long userId,
                              String username,
                              String nickname,
                              long calls,
                              long promptTokens,
                              long completionTokens,
                              long totalTokens) {}

    public record Anomaly(String source,
                          String level,
                          String summary,
                          LocalDateTime time) {}
}
