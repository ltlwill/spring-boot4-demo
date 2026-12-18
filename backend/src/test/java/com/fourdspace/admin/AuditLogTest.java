package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import com.fourdspace.admin.scheduler.JobHandlerRegistry;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditLogTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    JobHandlerRegistry jobHandlerRegistry;
    JdbcTemplate jdbc;
    String admin;
    String reader;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(
                new ClassPathResource("rbac-fixture.sql"),
                new ClassPathResource("audit-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void operationLogsCaptureSuccessFailureAndMaskSecrets() throws Exception {
        Map<String, Object> user = new HashMap<>();
        user.put("username", "audited-user");
        user.put("nickname", "日志用户");
        user.put("status", 1);
        user.put("password", "Secret123!");
        assertCode(request("POST", "/users", admin, user), 200);

        awaitOperLog("module = '用户管理' AND action = '新增用户'", 1);
        Map<String, Object> created = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE action = '新增用户' ORDER BY id DESC LIMIT 1");
        assertThat(created.get("status")).isEqualTo(1);
        assertThat(created.get("username")).isEqualTo("admin");
        assertThat(created.get("user_id")).isEqualTo(1L);
        assertThat((String) created.get("request_params")).contains("******", "audited-user")
                .doesNotContain("Secret123!");
        assertThat(created.get("oper_type")).isEqualTo(1);
        assertThat(created.get("request_method")).isEqualTo("POST");
        assertThat((String) created.get("request_url")).endsWith("/users");
        assertThat((Long) created.get("duration_ms")).isGreaterThanOrEqualTo(0);
        assertThat(created.get("oper_time")).isNotNull();

        assertThat(request("POST", "/users", admin, user).getInt("code")).isNotEqualTo(200);
        awaitOperLog("module = '用户管理' AND action = '新增用户' AND status = 0", 1);
        Map<String, Object> failed = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE action = '新增用户' AND status = 0 ORDER BY id DESC LIMIT 1");
        assertThat((String) failed.get("error_message")).contains("已存在");
        assertThat((String) failed.get("request_params")).doesNotContain("Secret123!");
    }

    @Test
    void operationLogsSkipForbiddenRequestsAndRecordLogModuleActions() throws Exception {
        Map<String, Object> user = new HashMap<>();
        user.put("username", "denied-user");
        user.put("nickname", "无权");
        user.put("status", 1);
        user.put("password", "Secret123!");
        assertCode(request("POST", "/users", reader, user), 403);
        Thread.sleep(200);
        assertThat(operLogCount("action = '新增用户'")).isZero();

        jdbc.update("INSERT INTO sys_oper_log (user_id, username, module, action, oper_type, status, oper_time) VALUES (1, 'admin', '用户管理', '新增用户', 1, 1, NOW())");
        long id = jdbc.queryForObject("SELECT MAX(id) FROM sys_oper_log", Long.class);
        assertCode(request("DELETE", "/oper-logs/" + id, admin, null), 200);
        awaitOperLog("module = '操作日志' AND action = '删除操作日志'", 1);
        Map<String, Object> selfLog = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE module = '操作日志' AND action = '删除操作日志' ORDER BY id DESC LIMIT 1");
        assertThat(selfLog.get("status")).isEqualTo(1);
        assertThat(selfLog.get("oper_type")).isEqualTo(3);
        assertThat((String) selfLog.get("request_params")).contains(String.valueOf(id));
    }

    @Test
    void loginLogsRecordPasswordLoginLogoutWithoutSecrets() throws Exception {
        Map<String, Object> wrong = Map.of("username", "admin", "password", "wrong-password", "rememberMe", false);
        assertThat(request("POST", "/auth/login", null, wrong).getInt("code")).isNotEqualTo(200);
        awaitLoginLog("event_type = 1 AND status = 0", 1);
        Map<String, Object> failed = jdbc.queryForMap(
                "SELECT * FROM sys_login_log WHERE event_type = 1 AND status = 0 ORDER BY id DESC LIMIT 1");
        assertThat(failed.get("username")).isEqualTo("admin");
        assertThat(failed.get("auth_type")).isEqualTo(1);
        assertThat((String) failed.get("message")).contains("用户名或密码错误").doesNotContain("wrong-password");
        assertThat(failed.get("client_ip")).isNotNull();

        Map<String, Object> ok = Map.of("username", "admin", "password", "123456", "rememberMe", false);
        JSONObject login = request("POST", "/auth/login", null, ok);
        assertCode(login, 200);
        awaitLoginLog("event_type = 1 AND status = 1", 1);
        Map<String, Object> success = jdbc.queryForMap(
                "SELECT * FROM sys_login_log WHERE event_type = 1 AND status = 1 ORDER BY id DESC LIMIT 1");
        assertThat(success.get("user_id")).isEqualTo(1L);
        assertThat(success.get("username")).isEqualTo("admin");
        assertThat(success.get("auth_type")).isEqualTo(1);
        String token = login.getJSONObject("data").getStr("tokenValue");
        assertThat(JSONUtil.toJsonStr(success)).doesNotContain(token, "123456");

        assertCode(request("POST", "/auth/logout", token, null), 200);
        awaitLoginLog("event_type = 2", 1);
        Map<String, Object> logout = jdbc.queryForMap(
                "SELECT * FROM sys_login_log WHERE event_type = 2 ORDER BY id DESC LIMIT 1");
        assertThat(logout.get("user_id")).isEqualTo(1L);
        assertThat(logout.get("username")).isEqualTo("admin");
        assertThat(logout.get("auth_type")).isEqualTo(3);
        assertThat(logout.get("status")).isEqualTo(1);

        assertThat(request("GET", "/auth/wecom/exchange?ticket=not-a-real-ticket", null, null)
                .getInt("code")).isNotEqualTo(200);
        awaitLoginLog("event_type = 1 AND status = 0 AND auth_type = 2", 1);
        Map<String, Object> exchange = jdbc.queryForMap(
                "SELECT * FROM sys_login_log WHERE auth_type = 2 AND status = 0 ORDER BY id DESC LIMIT 1");
        assertThat((String) exchange.get("message")).contains("登录凭证已失效").doesNotContain("not-a-real-ticket");
    }

    @Test
    void logPagesRequireLogPermissionsAndValidatePaging() throws Exception {
        assertCode(request("GET", "/oper-logs/page", null, null), 401);
        assertCode(request("GET", "/oper-logs/page", reader, null), 403);
        assertCode(request("GET", "/login-logs/page", reader, null), 403);
        assertCode(request("DELETE", "/oper-logs/clean", reader, null), 403);
        assertCode(request("DELETE", "/login-logs/clean", reader, null), 403);
        assertThat(request("GET", "/oper-logs/page?size=0", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/oper-logs/page?size=101", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/login-logs/page?current=0", admin, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void operationAndLoginLogQueriesWork() throws Exception {
        jdbc.update("DELETE FROM sys_oper_log");
        jdbc.update("DELETE FROM sys_login_log");
        jdbc.update("INSERT INTO sys_oper_log (user_id, username, module, action, oper_type, method, request_method, request_url, request_params, status, response_message, client_ip, duration_ms, oper_time) VALUES "
                + "(1, 'admin', '用户管理', '新增用户', 1, 'A.save', 'POST', '/users', '{\"username\":\"a\"}', 1, '操作成功', '127.0.0.1', 12, '2026-01-02 10:00:00'),"
                + "(2, 'reader', '角色管理', '删除角色', 3, 'A.remove', 'DELETE', '/roles/9', '{}', 0, NULL, '127.0.0.1', 8, '2026-01-03 11:00:00')");
        jdbc.update("UPDATE sys_oper_log SET error_message = '角色已绑定用户' WHERE status = 0");
        jdbc.update("INSERT INTO sys_login_log (user_id, username, event_type, auth_type, status, message, client_ip, login_time) VALUES "
                + "(1, 'admin', 1, 1, 1, '登录成功', '127.0.0.1', '2026-01-02 10:00:00'),"
                + "(2, 'reader', 1, 1, 0, '用户名或密码错误', '127.0.0.1', '2026-01-03 11:00:00')");

        JSONObject oper = request("GET", "/oper-logs/page?username=adm&module=" + encode("用户")
                + "&operType=1&status=1&startTime=" + encode("2026-01-01 00:00:00")
                + "&endTime=" + encode("2026-01-02 23:59:59"), admin, null);
        assertCode(oper, 200);
        assertThat(oper.getJSONObject("data").getLong("total")).isEqualTo(1);
        long operId = oper.getJSONObject("data").getJSONArray("records").getJSONObject(0).getLong("id");

        JSONObject detail = request("GET", "/oper-logs/" + operId, admin, null);
        assertCode(detail, 200);
        assertThat(detail.getJSONObject("data").getStr("action")).isEqualTo("新增用户");
        assertThat(request("GET", "/oper-logs/page?current=0", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/oper-logs/page?operType=9", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/oper-logs/page?startTime=bad", admin, null).getInt("code")).isNotEqualTo(200);

        JSONObject loginPage = request("GET", "/login-logs/page?username=rea&eventType=1&authType=1&status=0", admin, null);
        assertCode(loginPage, 200);
        assertThat(loginPage.getJSONObject("data").getLong("total")).isEqualTo(1);
        long loginId = loginPage.getJSONObject("data").getJSONArray("records").getJSONObject(0).getLong("id");
        assertCode(request("GET", "/login-logs/" + loginId, admin, null), 200);
        assertThat(request("GET", "/login-logs/999999", admin, null).getInt("code")).isNotEqualTo(200);

        HttpResponse<byte[]> operCsv = export("/oper-logs/export?module=" + encode("用户"), admin);
        assertThat(operCsv.statusCode()).isEqualTo(200);
        assertThat(operCsv.headers().firstValue("Content-Type").orElse("")).contains("text/csv");
        String csv = new String(operCsv.body(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF").contains("新增用户", "admin").doesNotContain("删除角色");

        HttpResponse<byte[]> loginCsv = export("/login-logs/export?authType=1", admin);
        String loginCsvText = new String(loginCsv.body(), StandardCharsets.UTF_8);
        assertThat(loginCsvText).startsWith("\uFEFF").contains("admin", "reader");

        JSONObject cleanByType = request("DELETE", "/oper-logs/clean?operType=1", admin, null);
        assertThat(cleanByType.getInt("code")).as("clean by type response: %s", cleanByType).isEqualTo(200);
        assertThat(operLogCount("oper_type = 1")).isZero();
        long remainingId = jdbc.queryForObject(
                "SELECT id FROM sys_oper_log WHERE module = '角色管理' AND action = '删除角色'", Long.class);
        assertThat(request("DELETE", "/oper-logs/" + remainingId, admin, null).getInt("code")).isEqualTo(200);
        JSONObject cleanAllOper = request("DELETE", "/oper-logs/clean", admin, null);
        assertThat(cleanAllOper.getInt("code")).as("clean all response: %s", cleanAllOper).isEqualTo(200);
        awaitOperLog("module = '操作日志' AND action = '清理操作日志'", 1);
        assertThat(operLogCount("module IN ('用户管理', '角色管理')")).isZero();

        assertThat(request("DELETE", "/login-logs/clean?status=0", admin, null).getInt("code")).isEqualTo(200);
        awaitOperLog("module = '登录日志' AND action = '清理登录日志'", 1);
        assertThat(request("DELETE", "/login-logs/clean", admin, null).getInt("code")).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_login_log", Long.class)).isZero();
    }

    @Test
    void retentionCleanHandlerRemovesLogsOlderThanRetentionDays() throws Exception {
        jdbc.update("DELETE FROM sys_oper_log");
        jdbc.update("DELETE FROM sys_login_log");
        jdbc.update("INSERT INTO sys_oper_log (user_id, username, module, action, oper_type, status, oper_time) VALUES "
                + "(1, 'old', '用户管理', '新增用户', 1, 1, DATEADD('DAY', -200, CURRENT_TIMESTAMP)),"
                + "(1, 'new', '用户管理', '新增用户', 1, 1, CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO sys_login_log (user_id, username, event_type, auth_type, status, message, login_time) VALUES "
                + "(1, 'old', 1, 1, 1, '登录成功', DATEADD('DAY', -200, CURRENT_TIMESTAMP)),"
                + "(1, 'new', 1, 1, 1, '登录成功', CURRENT_TIMESTAMP)");
        assertThat(jobHandlerRegistry.contains("auditLogClean")).isTrue();
        jobHandlerRegistry.get("auditLogClean").execute(null);
        assertThat(operLogCount("username = 'old'")).isZero();
        assertThat(operLogCount("username = 'new'")).isEqualTo(1);
        assertThat(loginLogCount("username = 'old'")).isZero();
        assertThat(loginLogCount("username = 'new'")).isEqualTo(1);
    }

    private long operLogCount(String where) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_oper_log WHERE " + where, Long.class);
    }

    private long loginLogCount(String where) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_login_log WHERE " + where, Long.class);
    }

    private void awaitOperLog(String where, long expected) throws InterruptedException {
        await(() -> operLogCount(where) >= expected, "等待操作日志超时: " + where);
    }

    private void awaitLoginLog(String where, long expected) throws InterruptedException {
        await(() -> loginLogCount(where) >= expected, "等待登录日志超时: " + where);
    }

    private void await(BooleanSupplier condition, String message) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(50);
        }
        fail(message);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private HttpResponse<byte[]> export(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (token != null) builder.header(StpUtil.getTokenName(), token);
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private JSONObject request(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .header("Content-Type", "application/json");
        if (token != null) builder.header(StpUtil.getTokenName(), token);
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)));
        String response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString()).body();
        return JSONUtil.parseObj(response);
    }

    private void assertCode(JSONObject response, int code) {
        assertThat(response.getInt("code")).as("response code, message: %s", response.getStr("message")).isEqualTo(code);
    }
}
