package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.service.system.config.SysConfigService;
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
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConfigManagementTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    SysConfigService configService;
    JdbcTemplate jdbc;
    String admin;
    String reader;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(
                new ClassPathResource("rbac-fixture.sql"),
                new ClassPathResource("config-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        configService.refreshCache();
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @AfterEach
    void clearCache() {
        configService.refreshCache();
    }

    @Test
    void configApiRequiresPermissionsAndListsAuditSwitches() throws Exception {
        assertCode(request("GET", "/configs?group=audit", null, null), 401);
        assertCode(request("GET", "/configs?group=audit", reader, null), 403);
        assertCode(request("PUT", "/configs/audit.oper-log.enabled", reader,
                Map.of("configValue", "false")), 403);

        JSONObject response = request("GET", "/configs?group=audit", admin, null);
        assertCode(response, 200);
        JSONArray data = response.getJSONArray("data");
        assertThat(data).hasSize(2);
        JSONObject first = data.getJSONObject(0);
        JSONObject second = data.getJSONObject(1);
        assertThat(first.getStr("configKey")).isEqualTo("audit.oper-log.enabled");
        assertThat(first.getStr("configValue")).isEqualTo("true");
        assertThat(first.getStr("valueType")).isEqualTo("boolean");
        assertThat(first.getStr("configGroup")).isEqualTo("audit");
        assertThat(first.getStr("configName")).isNotBlank();
        assertThat(second.getStr("configKey")).isEqualTo("audit.login-log.enabled");
        assertThat(second.getStr("configValue")).isEqualTo("true");
    }

    @Test
    void configUpdateValidatesKeyAndValue() throws Exception {
        JSONObject missing = request("PUT", "/configs/audit.not-exists", admin,
                Map.of("configValue", "true"));
        assertCode(missing, 404);
        assertThat(missing.getStr("message")).contains("配置项不存在");

        JSONObject invalidBoolean = request("PUT", "/configs/audit.oper-log.enabled", admin,
                Map.of("configValue", "maybe"));
        assertCode(invalidBoolean, 400);
        assertThat(invalidBoolean.getStr("message")).contains("true", "false");

        JSONObject blank = request("PUT", "/configs/audit.oper-log.enabled", admin,
                Map.of("configValue", " "));
        assertCode(blank, 400);

        JSONObject updated = request("PUT", "/configs/audit.oper-log.enabled", admin,
                Map.of("configValue", "FALSE"));
        assertCode(updated, 200);
        JSONObject data = updated.getJSONObject("data");
        assertThat(data.getStr("configKey")).isEqualTo("audit.oper-log.enabled");
        assertThat(data.getStr("configValue")).isEqualTo("false");
        assertThat(data.getLong("updateBy")).isEqualTo(1L);
        assertThat(data.getStr("updateTime")).isNotBlank();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT config_value, update_by, update_time FROM sys_config WHERE config_key = 'audit.oper-log.enabled'");
        assertThat(row.get("config_value")).isEqualTo("false");
        assertThat(row.get("update_by")).isEqualTo(1L);
        assertThat(row.get("update_time")).isNotNull();
    }

    @Test
    void operationLogSwitchTakesEffectWithoutRestart() throws Exception {
        JSONObject off = request("PUT", "/configs/audit.oper-log.enabled", admin,
                Map.of("configValue", "false"));
        assertCode(off, 200);
        awaitOperLog("module = '系统设置' AND action = '修改系统配置'", 1);
        Map<String, Object> changeLog = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE module = '系统设置' AND action = '修改系统配置' ORDER BY id DESC LIMIT 1");
        assertThat(changeLog.get("status")).isEqualTo(1);
        assertThat(changeLog.get("oper_type")).isEqualTo(2);
        assertThat((String) changeLog.get("request_params")).contains("audit.oper-log.enabled");

        jdbc.update("DELETE FROM sys_oper_log");
        assertCode(request("POST", "/users", admin, newUser("runtime-off-user")), 200);
        Thread.sleep(400);
        assertThat(operLogCount("1 = 1")).isZero();

        assertCode(request("PUT", "/configs/audit.oper-log.enabled", admin,
                Map.of("configValue", "true")), 200);
        Thread.sleep(250);
        assertThat(operLogCount("module = '系统设置' AND action = '修改系统配置'")).isZero();

        assertCode(request("POST", "/users", admin, newUser("runtime-on-user")), 200);
        awaitOperLog("module = '用户管理' AND action = '新增用户'", 1);
        assertThat(operLogCount("module = '用户管理' AND action = '新增用户'")).isEqualTo(1);
    }

    @Test
    void loginLogSwitchTakesEffectWithoutRestart() throws Exception {
        assertCode(request("PUT", "/configs/audit.login-log.enabled", admin,
                Map.of("configValue", "false")), 200);

        Map<String, Object> wrong = Map.of("username", "admin", "password", "wrong-password", "rememberMe", false);
        assertThat(request("POST", "/auth/login", null, wrong).getInt("code")).isNotEqualTo(200);
        Thread.sleep(400);
        assertThat(loginLogCount("1 = 1")).isZero();

        assertCode(request("PUT", "/configs/audit.login-log.enabled", admin,
                Map.of("configValue", "true")), 200);
        Map<String, Object> ok = Map.of("username", "admin", "password", "123456", "rememberMe", false);
        assertCode(request("POST", "/auth/login", null, ok), 200);
        awaitLoginLog("event_type = 1 AND status = 1", 1);
        assertThat(loginLogCount("event_type = 1 AND status = 1")).isEqualTo(1);
    }

    private Map<String, Object> newUser(String username) {
        Map<String, Object> user = new HashMap<>();
        user.put("username", username);
        user.put("nickname", username);
        user.put("status", 1);
        user.put("password", "Secret123!");
        return user;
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
