package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.config.AuditProperties;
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

@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"adm.audit.oper-log.enabled=false", "adm.audit.login-log.enabled=false"})
class AuditLogDisabledTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    AuditProperties properties;
    JdbcTemplate jdbc;
    String admin;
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
    }

    @Test
    void disabledSwitchesStopRecordingNewLogsWithoutBreakingBusiness() throws Exception {
        assertThat(properties.getOperLog().isEnabled()).isFalse();
        assertThat(properties.getLoginLog().isEnabled()).isFalse();

        Map<String, Object> user = new HashMap<>();
        user.put("username", "switch-off-user");
        user.put("nickname", "开关关闭");
        user.put("status", 1);
        user.put("password", "Secret123!");
        assertThat(request("POST", "/users", admin, user).getInt("code")).isEqualTo(200);

        assertThat(request("POST", "/auth/login", null,
                Map.of("username", "admin", "password", "123456", "rememberMe", false)).getInt("code")).isEqualTo(200);

        Thread.sleep(400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_oper_log", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_login_log", Long.class)).isZero();

        JSONObject page = request("GET", "/oper-logs/page", admin, null);
        assertThat(page.getInt("code")).isEqualTo(200);
        assertThat(page.getJSONObject("data").getLong("total")).isZero();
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
}
