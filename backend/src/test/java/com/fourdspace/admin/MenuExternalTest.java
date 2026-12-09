package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MenuExternalTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    JdbcTemplate jdbc;
    String admin;
    String reader;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        new ResourceDatabasePopulator(new ClassPathResource("rbac-fixture.sql")).execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void externalMenusAcceptHttpUrlsAndReachGrantedUsers() throws Exception {
        assertCode(request("POST", "/menus", admin,
                menu(2L, "外链报表", 4, "https://example.com/report", null, 50)), 200);
        long menuId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'https://example.com/report'", Long.class);
        assertCode(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(2, 3, menuId), "version", 0)), 200);
        JSONObject info = request("POST", "/auth/info", reader, null).getJSONObject("data");
        assertThat(info.getJSONArray("menus").toString())
                .contains("外链报表", "https://example.com/report");
    }

    @Test
    void externalMenusRejectInvalidUrlsAndHierarchy() throws Exception {
        assertThat(request("POST", "/menus", admin,
                menu(2L, "缺地址外链", 4, null, null, 51)).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/menus", admin,
                menu(2L, "非法地址外链", 4, "system/user", null, 52)).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/menus", admin,
                menu(2L, "非 http 外链", 4, "ftp://example.com/file", null, 53)).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/menus", admin,
                menu(3L, "挂在页面下的外链", 4, "https://example.com/nested", null, 54)).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/menus", admin,
                menu(2L, "非法权限外链", 4, "https://example.com/bad-perm", "BAD", 55)).getInt("code")).isNotEqualTo(200);
        assertCode(request("POST", "/menus", admin,
                menu(2L, "合法外链", 4, "https://example.com/ok", null, 56)), 200);
        long externalId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'https://example.com/ok'", Long.class);
        assertThat(request("POST", "/menus", admin,
                menu(externalId, "外链下的按钮", 3, null, "external:button", 1)).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/menus", admin, withId(
                menu(2L, "页面转外链", 4, "https://example.com/convert", null, 57), 3L)).getInt("code")).isNotEqualTo(200);
    }

    private Map<String, Object> menu(Long parentId, String name, int type, String routePath, String permission, int sortOrder) {
        Map<String, Object> data = new HashMap<>();
        data.put("parentId", parentId);
        data.put("menuName", name);
        data.put("menuType", type);
        data.put("routePath", routePath);
        data.put("permission", permission);
        data.put("sortOrder", sortOrder);
        data.put("visible", 1);
        data.put("status", 1);
        return data;
    }

    private Map<String, Object> withId(Map<String, Object> data, Long id) {
        data.put("id", id);
        return data;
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
