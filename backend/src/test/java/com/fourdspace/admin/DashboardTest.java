package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DashboardTest {

    @LocalServerPort
    int port;

    @Autowired
    DataSource dataSource;

    JdbcTemplate jdbc;
    final HttpClient client = HttpClient.newHttpClient();
    String admin;

    @BeforeEach
    void reset() {
        runScript("rbac-fixture.sql");
        runScript("ai-fixture.sql");
        runScript("job-fixture.sql");
        runScript("audit-fixture.sql");
        logoutAll();
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void overviewAggregatesRealStatisticsAndAnomalies() throws Exception {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime today1 = dayStart.plusHours(1);
        LocalDateTime today2 = dayStart.plusHours(2);
        LocalDateTime today3 = dayStart.plusHours(3);
        LocalDateTime yesterday = dayStart.minusDays(1).plusHours(12);
        LocalDateTime old = dayStart.minusDays(8).plusHours(12);

        jdbc.update("UPDATE sys_user SET create_time = ? WHERE id = 1", Timestamp.valueOf(yesterday));
        jdbc.update("UPDATE sys_user SET create_time = ? WHERE id = 4", Timestamp.valueOf(today1));
        jdbc.update("UPDATE sys_user SET create_time = ? WHERE id = 2", Timestamp.valueOf(old));

        jdbc.update("INSERT INTO sys_job_log (job_id, job_name, handler_key, status, message, start_time, duration_ms) VALUES (?,?,?,?,?,?,?)",
                1L, "日报任务", "dailyReport", 1, "ok", Timestamp.valueOf(today1), 100L);
        jdbc.update("INSERT INTO sys_job_log (job_id, job_name, handler_key, status, message, start_time, duration_ms) VALUES (?,?,?,?,?,?,?)",
                1L, "日报任务", "dailyReport", 0, "定时任务执行超时\n详情", Timestamp.valueOf(today2), 300L);
        jdbc.update("INSERT INTO sys_job_log (job_id, job_name, handler_key, status, message, start_time, duration_ms) VALUES (?,?,?,?,?,?,?)",
                2L, "清理任务", "cleanup", 2, "skipped", Timestamp.valueOf(yesterday), 50L);
        jdbc.update("INSERT INTO sys_job_log (job_id, job_name, handler_key, status, message, start_time, duration_ms) VALUES (?,?,?,?,?,?,?)",
                3L, "历史任务", "oldJob", 0, "old failure", Timestamp.valueOf(old), 999L);

        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, latency_ms, status, create_time) VALUES (?,?,?,?,?,?,?,?,?)",
                1L, "user", "敏感用户内容不应出现", null, null, null, null, "success", Timestamp.valueOf(today1));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, latency_ms, status, create_time) VALUES (?,?,?,?,?,?,?,?,?)",
                1L, "assistant", "好的", "mock-chat", 10, 20, 100, "success", Timestamp.valueOf(today1));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, latency_ms, status, create_time) VALUES (?,?,?,?,?,?,?,?,?)",
                1L, "assistant", "", "mock-chat", 5, 0, 200, "error", Timestamp.valueOf(today2));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, latency_ms, status, create_time) VALUES (?,?,?,?,?,?,?,?,?)",
                1L, "assistant", "部分", "mock-chat", 3, 4, 300, "interrupted", Timestamp.valueOf(yesterday));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, latency_ms, status, create_time) VALUES (?,?,?,?,?,?,?,?,?)",
                1L, "assistant", "old", "mock-chat", 100, 100, 500, "success", Timestamp.valueOf(old));

        jdbc.update("INSERT INTO sys_login_log (user_id, username, event_type, status, message, login_time) VALUES (?,?,?,?,?,?)",
                2L, "reader", 1, 0, "密码错误", Timestamp.valueOf(today3));
        jdbc.update("INSERT INTO sys_login_log (user_id, username, event_type, status, message, login_time) VALUES (?,?,?,?,?,?)",
                2L, "reader", 1, 0, "old failure", Timestamp.valueOf(old));
        jdbc.update("INSERT INTO sys_oper_log (user_id, username, module, action, status, error_message, oper_time) VALUES (?,?,?,?,?,?,?)",
                1L, "admin", "用户管理", "删除用户", 0, "cannot delete admin", Timestamp.valueOf(yesterday));

        String raw = rawGet("/dashboard/overview", admin);
        JSONObject response = JSONUtil.parseObj(raw);
        assertThat(response.getInt("code")).isEqualTo(200);
        JSONObject data = response.getJSONObject("data");

        assertThat(data.getLong("userTotal")).isEqualTo(4L);
        assertThat(data.getLong("userNew7d")).isEqualTo(2L);
        StpUtil.getStpLogic().createLoginSession(1L);
        assertThat(JSONUtil.parseObj(rawGet("/dashboard/overview", admin)).getJSONObject("data")
                .getLong("onlineUsers")).isEqualTo(2L);
        JSONArray userTrend = data.getJSONArray("userTrend");
        assertThat(userTrend).hasSize(7);
        assertThat(userTrend.getJSONObject(6).getStr("date")).isEqualTo(today.toString());
        assertThat(userTrend.getJSONObject(6).getLong("value")).isEqualTo(1L);
        assertThat(userTrend.getJSONObject(5).getLong("value")).isEqualTo(1L);
        assertThat(sum(userTrend, "value")).isEqualTo(2L);

        JSONObject task = data.getJSONObject("task");
        assertThat(task.getLong("total")).isEqualTo(3L);
        assertThat(task.getLong("success")).isEqualTo(1L);
        assertThat(task.getLong("failed")).isEqualTo(1L);
        assertThat(task.getLong("skipped")).isEqualTo(1L);
        assertThat(task.getDouble("successRate")).isEqualTo(50.0);
        assertThat(task.getDouble("avgDurationMs")).isEqualTo(150.0);
        JSONArray taskTrend = task.getJSONArray("trend");
        assertThat(taskTrend).hasSize(7);
        assertThat(sum(taskTrend, "success")).isEqualTo(1L);
        assertThat(sum(taskTrend, "failed")).isEqualTo(1L);
        assertThat(sum(taskTrend, "skipped")).isEqualTo(1L);

        JSONObject ai = data.getJSONObject("ai");
        assertThat(ai.getLong("calls")).isEqualTo(3L);
        assertThat(ai.getLong("success")).isEqualTo(1L);
        assertThat(ai.getLong("failed")).isEqualTo(1L);
        assertThat(ai.getLong("interrupted")).isEqualTo(1L);
        assertThat(ai.getLong("promptTokens")).isEqualTo(18L);
        assertThat(ai.getLong("completionTokens")).isEqualTo(24L);
        assertThat(ai.getDouble("avgLatencyMs")).isEqualTo(200.0);
        JSONArray aiTrend = ai.getJSONArray("trend");
        assertThat(aiTrend).hasSize(7);
        assertThat(sum(aiTrend, "calls")).isEqualTo(3L);
        assertThat(sum(aiTrend, "promptTokens")).isEqualTo(18L);
        assertThat(sum(aiTrend, "completionTokens")).isEqualTo(24L);

        assertThat(data.getLong("anomalyCount")).isEqualTo(5L);
        JSONArray anomalies = data.getJSONArray("recentAnomalies");
        assertThat(anomalies).hasSize(5);
        List<JSONObject> items = anomalies.toList(JSONObject.class);
        assertThat(items).extracting(item -> item.getStr("source"))
                .containsExactlyInAnyOrder("job", "ai", "ai", "login", "operation");
        JSONObject jobAnomaly = items.stream().filter(item -> "job".equals(item.getStr("source")))
                .findFirst().orElseThrow();
        assertThat(jobAnomaly.getStr("level")).isEqualTo("error");
        assertThat(jobAnomaly.getStr("summary")).contains("日报任务").contains("定时任务执行超时");
        assertThat(jobAnomaly.getStr("summary")).doesNotContain("\n");
        assertThat(items.stream().filter(item -> "ai".equals(item.getStr("source"))).map(item -> item.getStr("summary")))
                .anyMatch(summary -> summary.contains("mock-chat"));
        assertThat(items.stream().filter(item -> "login".equals(item.getStr("source"))).map(item -> item.getStr("summary")))
                .anyMatch(summary -> summary.contains("reader"));
        assertThat(items.stream().filter(item -> "operation".equals(item.getStr("source"))).map(item -> item.getStr("summary")))
                .anyMatch(summary -> summary.contains("用户管理") && summary.contains("删除用户"));
        assertThat(raw).doesNotContain("敏感用户内容不应出现");
        assertThat(data.getStr("generatedAt")).isNotBlank();
        assertThat(data.getJSONArray("aiTopUsers")).isEmpty();

        assertThat(JSONUtil.parseObj(rawGet("/dashboard/overview", null)).getInt("code")).isEqualTo(401);
    }

    @Test
    void overviewRanksTopAiUsersByTokensThenCalls() throws Exception {
        LocalDateTime now = LocalDate.now().atStartOfDay().plusHours(1);
        jdbc.update("INSERT INTO ai_conversation (id, user_id, title, deleted) VALUES (?,?,?,?)",
                1L, 1L, "管理员会话", 0L);
        jdbc.update("INSERT INTO ai_conversation (id, user_id, title, deleted) VALUES (?,?,?,?)",
                2L, 2L, "只读用户会话", 0L);
        jdbc.update("INSERT INTO ai_conversation (id, user_id, title, deleted) VALUES (?,?,?,?)",
                3L, 2L, "已删除会话", 3L);

        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                1L, "assistant", "a1", "mock-chat", 10, 20, "success", Timestamp.valueOf(now));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                1L, "assistant", "a2", "mock-chat", 5, 0, "error", Timestamp.valueOf(now));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                1L, "assistant", "a3", "mock-chat", 3, 4, "interrupted", Timestamp.valueOf(now));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                1L, "assistant", "old", "mock-chat", 100, 100, "success", Timestamp.valueOf(now.minusDays(8)));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                2L, "assistant", "r1", "mock-chat", 50, 60, "success", Timestamp.valueOf(now));
        jdbc.update("INSERT INTO ai_message (conversation_id, role, content, model_code, prompt_tokens, completion_tokens, status, create_time) VALUES (?,?,?,?,?,?,?,?)",
                3L, "assistant", "r2", "mock-chat", 1, 1, "success", Timestamp.valueOf(now));

        JSONObject data = JSONUtil.parseObj(rawGet("/dashboard/overview", admin)).getJSONObject("data");
        JSONArray top = data.getJSONArray("aiTopUsers");
        assertThat(top).hasSize(2);

        JSONObject reader = top.getJSONObject(0);
        assertThat(reader.getLong("userId")).isEqualTo(2L);
        assertThat(reader.getStr("username")).isEqualTo("reader");
        assertThat(reader.getStr("nickname")).isEqualTo("只读用户");
        assertThat(reader.getLong("calls")).isEqualTo(2L);
        assertThat(reader.getLong("promptTokens")).isEqualTo(51L);
        assertThat(reader.getLong("completionTokens")).isEqualTo(61L);
        assertThat(reader.getLong("totalTokens")).isEqualTo(112L);

        JSONObject adminUser = top.getJSONObject(1);
        assertThat(adminUser.getLong("userId")).isEqualTo(1L);
        assertThat(adminUser.getStr("username")).isEqualTo("admin");
        assertThat(adminUser.getLong("calls")).isEqualTo(3L);
        assertThat(adminUser.getLong("promptTokens")).isEqualTo(18L);
        assertThat(adminUser.getLong("completionTokens")).isEqualTo(24L);
        assertThat(adminUser.getLong("totalTokens")).isEqualTo(42L);
    }

    private long sum(JSONArray array, String field) {
        long total = 0;
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            Number value = (Number) item.get(field);
            total += value == null ? 0 : value.longValue();
        }
        return total;
    }

    private String rawGet(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString()).body();
    }

    private void logoutAll() {
        List<String> tokens = StpUtil.searchTokenValue("", 0, -1, true);
        if (tokens == null) return;
        String prefix = StpUtil.getStpLogic().splicingKeyTokenValue("");
        for (String key : tokens) {
            String token = key.startsWith(prefix) ? key.substring(prefix.length()) : key;
            if (!token.isBlank()) {
                StpUtil.logoutByTokenValue(token);
            }
        }
    }

    private void runScript(String name) {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource(name));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
    }
}
