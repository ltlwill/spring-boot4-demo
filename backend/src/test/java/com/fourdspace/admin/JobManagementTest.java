package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.scheduler.DynamicJobScheduler;
import org.junit.jupiter.api.AfterEach;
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
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class JobManagementTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    DynamicJobScheduler scheduler;
    JdbcTemplate jdbc;
    String admin;
    String reader;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        scheduler.cancelAll();
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(
                new ClassPathResource("rbac-fixture.sql"),
                new ClassPathResource("job-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @AfterEach
    void stopJobs() {
        scheduler.cancelAll();
    }

    @Test
    void endpointsRequireLoginAndJobPermissions() throws Exception {
        assertCode(request("GET", "/jobs/page", null, null), 401);
        assertCode(request("GET", "/jobs/page", reader, null), 403);
        assertCode(request("POST", "/jobs", reader, job("reader-job", "demoTick", "*/5 * * * * *", 1)), 403);
        assertCode(request("POST", "/jobs/1/run", reader, null), 403);
        assertCode(request("GET", "/jobs/1/logs", reader, null), 403);

        JSONArray handlers = request("GET", "/jobs/handlers", admin, null)
                .getJSONArray("data");
        assertThat(handlers.toList(JSONObject.class))
                .anyMatch(handler -> "demoTick".equals(handler.getStr("value")));
    }

    @Test
    void crudReschedulesJobsImmediatelyAndValidatesInput() throws Exception {
        assertCode(request("POST", "/jobs", admin, job("演示任务", "demoTick", "*/5 * * * * *", 1)), 200);
        long id = jobId("演示任务");
        assertThat(scheduler.isScheduled(id)).isTrue();

        JSONObject page = request("GET", "/jobs/page?jobName=演示&status=1", admin, null).getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        JSONObject created = page.getJSONArray("records").getJSONObject(0);
        assertThat(created.getStr("handlerKey")).isEqualTo("demoTick");
        assertThat(created.getStr("cronExpression")).isEqualTo("*/5 * * * * *");
        assertThat(created.getStr("nextRunTime")).isNotBlank();

        assertThat(request("POST", "/jobs", admin, job("演示任务", "demoTick", "*/5 * * * * *", 1))
                .getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/jobs", admin, job("未知执行器", "missing", "*/5 * * * * *", 1))
                .getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/jobs", admin, job("非法Cron", "demoTick", "bad cron", 1))
                .getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/jobs/page?size=0", admin, null).getInt("code")).isNotEqualTo(200);

        Map<String, Object> update = job("演示任务（改）", "demoTick", "0 * * * * *", 1);
        update.put("id", id);
        assertCode(request("PUT", "/jobs", admin, update), 200);
        assertThat(scheduler.isScheduled(id)).isTrue();
        JSONObject updated = request("GET", "/jobs/page?jobName=演示", admin, null)
                .getJSONObject("data").getJSONArray("records").getJSONObject(0);
        assertThat(updated.getStr("jobName")).isEqualTo("演示任务（改）");
        assertThat(updated.getStr("cronExpression")).isEqualTo("0 * * * * *");

        assertCode(request("PUT", "/jobs/" + id + "/status", admin, Map.of("status", 0)), 200);
        assertThat(scheduler.isScheduled(id)).isFalse();
        assertThat(request("GET", "/jobs/page?status=1", admin, null).getJSONObject("data").getLong("total")).isZero();
        assertCode(request("PUT", "/jobs/" + id + "/status", admin, Map.of("status", 1)), 200);
        assertThat(scheduler.isScheduled(id)).isTrue();

        assertCode(request("DELETE", "/jobs/" + id, admin, null), 200);
        assertThat(scheduler.isScheduled(id)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_job_log WHERE job_id = ?", Long.class, id)).isZero();
        assertThat(request("DELETE", "/jobs/" + id, admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/jobs/" + id + "/logs", admin, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void enabledJobsExecuteOnScheduleAndManualRunWorksForDisabledJobs() throws Exception {
        assertCode(request("POST", "/jobs", admin, job("每秒任务", "demoTick", "*/1 * * * * *", 1)), 200);
        long id = jobId("每秒任务");
        awaitLogCount(id, 1, 6000);
        assertThat(jdbc.queryForObject(
                "SELECT last_run_status FROM sys_job WHERE id = ?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT last_run_message FROM sys_job WHERE id = ?", String.class, id)).isEqualTo("执行成功");

        JSONObject logs = request("GET", "/jobs/" + id + "/logs", admin, null).getJSONObject("data");
        assertThat(logs.getLong("total")).isGreaterThanOrEqualTo(1);
        JSONObject latest = logs.getJSONArray("records").getJSONObject(0);
        assertThat(latest.getInt("status")).isEqualTo(1);
        assertThat(latest.getStr("jobName")).isEqualTo("每秒任务");
        assertThat(latest.getLong("durationMs")).isGreaterThanOrEqualTo(0);

        assertCode(request("PUT", "/jobs/" + id + "/status", admin, Map.of("status", 0)), 200);
        long before = logCount(id);
        assertCode(request("POST", "/jobs/" + id + "/run", admin, null), 200);
        awaitLogCount(id, before + 1, 5000);
    }

    @Test
    void disabledJobsStayUnscheduledUntilEnabled() throws Exception {
        assertCode(request("POST", "/jobs", admin, job("停用任务", "demoTick", "*/1 * * * * *", 0)), 200);
        long id = jobId("停用任务");
        assertThat(scheduler.isScheduled(id)).isFalse();
        Thread.sleep(1500);
        assertThat(logCount(id)).isZero();

        assertCode(request("PUT", "/jobs/" + id + "/status", admin, Map.of("status", 1)), 200);
        assertThat(scheduler.isScheduled(id)).isTrue();
        awaitLogCount(id, 1, 6000);
    }

    private Map<String, Object> job(String name, String handler, String cron, int status) {
        Map<String, Object> data = new HashMap<>();
        data.put("jobName", name);
        data.put("handlerKey", handler);
        data.put("cronExpression", cron);
        data.put("jobParams", "{\"source\":\"test\"}");
        data.put("status", status);
        data.put("remark", "测试任务");
        return data;
    }

    private long jobId(String name) {
        return jdbc.queryForObject("SELECT id FROM sys_job WHERE job_name = ?", Long.class, name);
    }

    private long logCount(long jobId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_job_log WHERE job_id = ?", Long.class, jobId);
    }

    private void awaitLogCount(long jobId, long expected, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (logCount(jobId) >= expected) {
                return;
            }
            Thread.sleep(100);
        }
        fail("等待任务 " + jobId + " 产生 " + expected + " 条日志超时");
    }

    private JSONObject request(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)));
        String response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString()).body();
        return JSONUtil.parseObj(response);
    }

    private void assertCode(JSONObject response, int code) {
        assertThat(response.getInt("code")).as("response code, message: %s", response.getStr("message")).isEqualTo(code);
    }
}
