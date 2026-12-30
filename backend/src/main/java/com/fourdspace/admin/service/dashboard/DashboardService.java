package com.fourdspace.admin.service.dashboard;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.AiDaily;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.AiStat;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.AiUserUsage;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.Anomaly;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.DailyValue;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.TaskDaily;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO.TaskStat;
import com.fourdspace.admin.entity.ai.AiConversation;
import com.fourdspace.admin.entity.ai.AiMessage;
import com.fourdspace.admin.entity.system.job.SysJobLog;
import com.fourdspace.admin.entity.system.log.SysLoginLog;
import com.fourdspace.admin.entity.system.log.SysOperLog;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.ai.AiConversationMapper;
import com.fourdspace.admin.mapper.ai.AiMessageMapper;
import com.fourdspace.admin.mapper.system.job.SysJobLogMapper;
import com.fourdspace.admin.mapper.system.log.SysLoginLogMapper;
import com.fourdspace.admin.mapper.system.log.SysOperLogMapper;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import com.fourdspace.admin.service.system.online.OnlineSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 仪表盘统计：近 7 天窗口内按日分桶聚合，兼容 H2 / MySQL。
 */
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class DashboardService {

    private static final int TREND_DAYS = 7;
    private static final int MAX_ANOMALIES = 10;
    private static final int MAX_SUMMARY_LENGTH = 120;
    private static final int TOP_AI_USERS = 20;

    private static final int JOB_SUCCESS = 1;
    private static final int JOB_FAILED = 0;
    private static final int JOB_SKIPPED = 2;
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String AI_SUCCESS = "success";
    private static final String AI_ERROR = "error";
    private static final String AI_INTERRUPTED = "interrupted";

    private final SysUserMapper userMapper;
    private final SysJobLogMapper jobLogMapper;
    private final AiMessageMapper messageMapper;
    private final AiConversationMapper conversationMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysOperLogMapper operLogMapper;
    private final OnlineSessionService onlineSessionService;

    public DashboardOverviewVO overview() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        LocalDateTime since = startDate.atStartOfDay();
        List<String> dates = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            dates.add(startDate.plusDays(i).toString());
        }

        long userTotal = userMapper.selectCount(null);
        List<SysUser> newUsers = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .select(SysUser::getCreateTime)
                .ge(SysUser::getCreateTime, since));
        Map<String, Long> userBuckets = new HashMap<>();
        for (SysUser user : newUsers) {
            if (user.getCreateTime() != null) {
                userBuckets.merge(user.getCreateTime().toLocalDate().toString(), 1L, Long::sum);
            }
        }
        List<DailyValue> userTrend = dates.stream()
                .map(date -> new DailyValue(date, userBuckets.getOrDefault(date, 0L)))
                .toList();

        List<SysJobLog> jobLogs = jobLogMapper.selectList(Wrappers.<SysJobLog>lambdaQuery()
                .select(SysJobLog::getId, SysJobLog::getJobName, SysJobLog::getStatus,
                        SysJobLog::getMessage, SysJobLog::getStartTime, SysJobLog::getDurationMs)
                .ge(SysJobLog::getStartTime, since));
        TaskStat taskStat = buildTaskStat(jobLogs, dates);

        List<AiMessage> aiMessages = messageMapper.selectList(Wrappers.<AiMessage>lambdaQuery()
                .select(AiMessage::getId, AiMessage::getConversationId, AiMessage::getStatus,
                        AiMessage::getCreateTime, AiMessage::getModelCode, AiMessage::getPromptTokens,
                        AiMessage::getCompletionTokens, AiMessage::getLatencyMs)
                .eq(AiMessage::getRole, ROLE_ASSISTANT)
                .ge(AiMessage::getCreateTime, since));
        AiStat aiStat = buildAiStat(aiMessages, dates);
        List<AiUserUsage> aiTopUsers = buildAiTopUsers(aiMessages);

        List<SysLoginLog> failedLogins = loginLogMapper.selectList(Wrappers.<SysLoginLog>lambdaQuery()
                .select(SysLoginLog::getId, SysLoginLog::getUsername, SysLoginLog::getStatus,
                        SysLoginLog::getLoginTime)
                .eq(SysLoginLog::getStatus, 0)
                .ge(SysLoginLog::getLoginTime, since));
        List<SysOperLog> failedOperations = operLogMapper.selectList(Wrappers.<SysOperLog>lambdaQuery()
                .select(SysOperLog::getId, SysOperLog::getModule, SysOperLog::getAction,
                        SysOperLog::getStatus, SysOperLog::getOperTime)
                .eq(SysOperLog::getStatus, 0)
                .ge(SysOperLog::getOperTime, since));

        List<Anomaly> anomalies = new ArrayList<>();
        for (SysJobLog log : jobLogs) {
            if (Integer.valueOf(JOB_FAILED).equals(log.getStatus())) {
                String summary = "任务「" + safeText(log.getJobName(), "未命名任务") + "」执行失败";
                if (log.getMessage() != null && !log.getMessage().isBlank()) {
                    summary += "：" + log.getMessage();
                }
                anomalies.add(new Anomaly("job", "error", truncate(summary), log.getStartTime()));
            }
        }
        long aiFailures = 0;
        for (AiMessage message : aiMessages) {
            if (AI_ERROR.equals(message.getStatus())) {
                aiFailures++;
                anomalies.add(new Anomaly("ai", "error",
                        "模型 " + safeText(message.getModelCode(), "未知模型") + " 生成失败",
                        message.getCreateTime()));
            } else if (AI_INTERRUPTED.equals(message.getStatus())) {
                aiFailures++;
                anomalies.add(new Anomaly("ai", "warning",
                        "模型 " + safeText(message.getModelCode(), "未知模型") + " 生成被中断",
                        message.getCreateTime()));
            }
        }
        for (SysLoginLog log : failedLogins) {
            anomalies.add(new Anomaly("login", "warning",
                    "账号 " + safeText(log.getUsername(), "未知用户") + " 登录失败",
                    log.getLoginTime()));
        }
        for (SysOperLog log : failedOperations) {
            anomalies.add(new Anomaly("operation", "error",
                    "操作「" + safeText(log.getModule(), "系统") + " / " + safeText(log.getAction(), "未知操作") + "」失败",
                    log.getOperTime()));
        }
        long anomalyCount = (long) (jobLogs.stream()
                .filter(log -> Integer.valueOf(JOB_FAILED).equals(log.getStatus()))
                .count()) + aiFailures + failedLogins.size() + failedOperations.size();
        anomalies.sort(Comparator
                .comparing(Anomaly::time, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Anomaly::source));
        List<Anomaly> recentAnomalies = anomalies.size() > MAX_ANOMALIES
                ? List.copyOf(anomalies.subList(0, MAX_ANOMALIES))
                : List.copyOf(anomalies);

        long onlineUsers = onlineSessionService.onlineCount();
        return new DashboardOverviewVO(
                userTotal,
                newUsers.size(),
                userTrend,
                onlineUsers,
                taskStat,
                aiStat,
                aiTopUsers,
                recentAnomalies,
                anomalyCount,
                LocalDateTime.now());
    }

    private TaskStat buildTaskStat(List<SysJobLog> logs, List<String> dates) {
        Map<String, TaskBucket> buckets = initBuckets(dates, TaskBucket::new);
        long success = 0;
        long failed = 0;
        long skipped = 0;
        long durationSum = 0;
        long durationCount = 0;
        for (SysJobLog log : logs) {
            TaskBucket bucket = log.getStartTime() == null
                    ? null : buckets.get(log.getStartTime().toLocalDate().toString());
            Integer status = log.getStatus();
            if (Integer.valueOf(JOB_SUCCESS).equals(status)) {
                success++;
                if (bucket != null) bucket.success++;
            } else if (Integer.valueOf(JOB_FAILED).equals(status)) {
                failed++;
                if (bucket != null) bucket.failed++;
            } else if (Integer.valueOf(JOB_SKIPPED).equals(status)) {
                skipped++;
                if (bucket != null) bucket.skipped++;
            }
            if (log.getDurationMs() != null) {
                durationSum += log.getDurationMs();
                durationCount++;
            }
        }
        List<TaskDaily> trend = dates.stream()
                .map(date -> {
                    TaskBucket b = buckets.get(date);
                    return new TaskDaily(date, b.success, b.failed, b.skipped);
                })
                .toList();
        return new TaskStat(logs.size(), success, failed, skipped,
                percent(success, success + failed),
                average(durationSum, durationCount),
                trend);
    }

    private List<AiUserUsage> buildAiTopUsers(List<AiMessage> messages) {
        if (messages.isEmpty()) return List.of();
        Map<Long, AiUserBucket> byConversation = new HashMap<>();
        for (AiMessage message : messages) {
            if (message.getConversationId() == null) continue;
            AiUserBucket bucket = byConversation.computeIfAbsent(message.getConversationId(), key -> new AiUserBucket());
            bucket.calls++;
            bucket.promptTokens += message.getPromptTokens() == null ? 0 : message.getPromptTokens();
            bucket.completionTokens += message.getCompletionTokens() == null ? 0 : message.getCompletionTokens();
        }
        if (byConversation.isEmpty()) return List.of();

        List<AiConversation> conversations = conversationMapper.selectOwnersByIds(byConversation.keySet());
        Map<Long, AiUserBucket> byUser = new HashMap<>();
        for (AiConversation conversation : conversations) {
            if (conversation.getUserId() == null) continue;
            AiUserBucket source = byConversation.get(conversation.getId());
            if (source == null) continue;
            byUser.computeIfAbsent(conversation.getUserId(), key -> new AiUserBucket()).merge(source);
        }
        if (byUser.isEmpty()) return List.of();

        List<SysUser> users = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .select(SysUser::getId, SysUser::getUsername, SysUser::getNickname)
                .in(SysUser::getId, byUser.keySet()));
        Map<Long, SysUser> userMap = new HashMap<>();
        for (SysUser user : users) {
            userMap.put(user.getId(), user);
        }
        return byUser.entrySet().stream()
                .sorted(Comparator
                        .comparingLong((Map.Entry<Long, AiUserBucket> entry) -> entry.getValue().totalTokens())
                        .reversed()
                        .thenComparing(Comparator
                                .comparingLong((Map.Entry<Long, AiUserBucket> entry) -> entry.getValue().calls)
                                .reversed())
                        .thenComparingLong(Map.Entry::getKey))
                .limit(TOP_AI_USERS)
                .map(entry -> {
                    Long userId = entry.getKey();
                    AiUserBucket bucket = entry.getValue();
                    SysUser user = userMap.get(userId);
                    return new AiUserUsage(
                            userId,
                            user == null || user.getUsername() == null ? "" : user.getUsername(),
                            user == null || user.getNickname() == null ? "" : user.getNickname(),
                            bucket.calls,
                            bucket.promptTokens,
                            bucket.completionTokens,
                            bucket.totalTokens());
                })
                .toList();
    }

    private AiStat buildAiStat(List<AiMessage> messages, List<String> dates) {
        Map<String, AiBucket> buckets = initBuckets(dates, AiBucket::new);
        long success = 0;
        long failed = 0;
        long interrupted = 0;
        long promptTokens = 0;
        long completionTokens = 0;
        long latencySum = 0;
        long latencyCount = 0;
        for (AiMessage message : messages) {
            AiBucket bucket = message.getCreateTime() == null
                    ? null : buckets.get(message.getCreateTime().toLocalDate().toString());
            int prompt = message.getPromptTokens() == null ? 0 : message.getPromptTokens();
            int completion = message.getCompletionTokens() == null ? 0 : message.getCompletionTokens();
            promptTokens += prompt;
            completionTokens += completion;
            boolean isFailed = AI_ERROR.equals(message.getStatus());
            if (AI_SUCCESS.equals(message.getStatus())) {
                success++;
            } else if (isFailed) {
                failed++;
            } else if (AI_INTERRUPTED.equals(message.getStatus())) {
                interrupted++;
            }
            if (bucket != null) {
                bucket.calls++;
                if (isFailed) bucket.failed++;
                bucket.promptTokens += prompt;
                bucket.completionTokens += completion;
            }
            if (message.getLatencyMs() != null) {
                latencySum += message.getLatencyMs();
                latencyCount++;
            }
        }
        List<AiDaily> trend = dates.stream()
                .map(date -> {
                    AiBucket b = buckets.get(date);
                    return new AiDaily(date, b.calls, b.failed, b.promptTokens, b.completionTokens);
                })
                .toList();
        return new AiStat(messages.size(), success, failed, interrupted,
                promptTokens, completionTokens, average(latencySum, latencyCount), trend);
    }

    private static <T> Map<String, T> initBuckets(List<String> dates, java.util.function.Supplier<T> factory) {
        Map<String, T> buckets = new HashMap<>();
        for (String date : dates) {
            buckets.put(date, factory.get());
        }
        return buckets;
    }

    private static Double percent(long numerator, long denominator) {
        if (denominator <= 0) return null;
        return Math.round(numerator * 10000.0 / denominator) / 100.0;
    }

    private static Double average(long sum, long count) {
        if (count <= 0) return null;
        return Math.round(sum * 10.0 / count) / 10.0;
    }

    private static String safeText(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.replaceAll("\\s+", " ").trim();
    }

    private static String truncate(String value) {
        String flat = value.replaceAll("\\s+", " ").trim();
        if (flat.codePointCount(0, flat.length()) <= MAX_SUMMARY_LENGTH) return flat;
        return flat.substring(0, flat.offsetByCodePoints(0, MAX_SUMMARY_LENGTH)) + "...";
    }

    private static final class TaskBucket {
        long success;
        long failed;
        long skipped;
    }

    private static final class AiBucket {
        long calls;
        long failed;
        long promptTokens;
        long completionTokens;
    }

    private static final class AiUserBucket {
        long calls;
        long promptTokens;
        long completionTokens;

        long totalTokens() {
            return promptTokens + completionTokens;
        }

        void merge(AiUserBucket other) {
            calls += other.calls;
            promptTokens += other.promptTokens;
            completionTokens += other.completionTokens;
        }
    }
}
