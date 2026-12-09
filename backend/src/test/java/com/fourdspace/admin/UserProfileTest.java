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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserProfileTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    JdbcTemplate jdbc;
    String admin;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource("rbac-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
    }

    @Test
    void profileFieldsAreCreatedFilteredAndDuplicatesRejected() throws Exception {
        assertCode(request("POST", "/users", admin, user("phone_user", "13800138000", 1, "a@b.com", "备注")), 200);

        JSONObject page = request("GET", "/users/page?phone=1380", admin, null).getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        JSONObject created = page.getJSONArray("records").getJSONObject(0);
        assertThat(created.getStr("phone")).isEqualTo("13800138000");
        assertThat(created.getInt("gender")).isEqualTo(1);
        assertThat(created.getStr("email")).isEqualTo("a@b.com");
        assertThat(created.getStr("remark")).isEqualTo("备注");

        JSONObject duplicate = request("POST", "/users", admin, user("phone_user2", "13800138000", 0, null, null));
        assertThat(duplicate.getInt("code")).isNotEqualTo(200);
        assertThat(duplicate.getStr("message")).contains("手机号已存在");

        assertThat(request("POST", "/users", admin, user("phone_user3", "123", 0, null, null)).getInt("code"))
                .isNotEqualTo(200);
        assertThat(request("POST", "/users", admin, user("phone_user4", null, 0, "not-an-email", null)).getInt("code"))
                .isNotEqualTo(200);

        assertThat(request("GET", "/users/page?phone=9999", admin, null)
                .getJSONObject("data").getLong("total")).isZero();
    }

    @Test
    void updateCanClearOptionalFieldsAndChangeGender() throws Exception {
        assertCode(request("POST", "/users", admin, user("clear_user", "13900139000", 1, "c@d.com", "旧备注")), 200);
        JSONObject row = request("GET", "/users/page?username=clear_user", admin, null)
                .getJSONObject("data").getJSONArray("records").getJSONObject(0);

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", row.getLong("id"));
        payload.put("username", "clear_user");
        payload.put("nickname", "改名");
        payload.put("gender", 2);
        payload.put("status", 1);
        payload.put("version", row.getInt("version"));
        assertCode(request("PUT", "/users", admin, payload), 200);

        JSONObject updated = request("GET", "/users/page?username=clear_user", admin, null)
                .getJSONObject("data").getJSONArray("records").getJSONObject(0);
        assertThat(updated.getStr("phone")).isNull();
        assertThat(updated.getStr("email")).isNull();
        assertThat(updated.getStr("remark")).isNull();
        assertThat(updated.getInt("gender")).isEqualTo(2);
        assertThat(updated.getStr("nickname")).isEqualTo("改名");
    }

    private Map<String, Object> user(String username, String phone, int gender, String email, String remark) {
        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        body.put("nickname", username);
        body.put("phone", phone);
        body.put("gender", gender);
        body.put("email", email);
        body.put("remark", remark);
        body.put("status", 1);
        body.put("password", "abc12345");
        return body;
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
