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
class ChangePasswordTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource("rbac-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
    }

    @Test
    void accountWithoutLocalPasswordCanSetOneDirectly() throws Exception {
        String token = StpUtil.getStpLogic().createLoginSession(3L);
        assertThat(request("POST", "/auth/info", token, null).getJSONObject("data").getBool("hasPassword")).isFalse();

        assertThat(change(token, "", "newpass88").getInt("code")).isEqualTo(200);

        assertThat(request("POST", "/auth/info", token, null).getJSONObject("data").getBool("hasPassword")).isTrue();
        assertThat(login("unassigned", "newpass88").getInt("code")).isEqualTo(200);
    }

    @Test
    void validatesOldPasswordStrengthAndUniqueness() throws Exception {
        String token = StpUtil.getStpLogic().createLoginSession(2L);

        JSONObject wrongOld = change(token, "wrong-pass", "newpass88");
        assertThat(wrongOld.getInt("code")).as("response: %s", wrongOld).isNotEqualTo(200);
        assertThat(wrongOld.getStr("message")).contains("当前密码不正确");

        JSONObject weak = change(token, "reader-pass", "123456");
        assertThat(weak.getInt("code")).isNotEqualTo(200);

        assertThat(change(token, "reader-pass", "newpass88").getInt("code")).isEqualTo(200);
        assertThat(login("reader", "reader-pass").getInt("code")).isNotEqualTo(200);
        assertThat(login("reader", "newpass88").getInt("code")).isEqualTo(200);

        JSONObject sameAgain = change(token, "newpass88", "newpass88");
        assertThat(sameAgain.getInt("code")).isNotEqualTo(200);
        assertThat(sameAgain.getStr("message")).contains("不能与当前密码相同");
    }

    @Test
    void keepsCurrentSessionAndKicksOtherDevices() throws Exception {
        String current = StpUtil.getStpLogic().createLoginSession(3L);
        String other = StpUtil.getStpLogic().createLoginSession(3L);

        assertThat(change(current, "", "newpass88").getInt("code")).isEqualTo(200);

        assertThat(request("POST", "/auth/info", current, null).getInt("code")).isEqualTo(200);
        assertThat(request("POST", "/auth/info", other, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void requiresLogin() throws Exception {
        JSONObject response = request("PUT", "/auth/password", null,
                Map.of("oldPassword", "x", "newPassword", "newpass88"));
        assertThat(response.getInt("code")).isNotEqualTo(200);
    }

    private JSONObject change(String token, String oldPassword, String newPassword) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", oldPassword);
        body.put("newPassword", newPassword);
        return request("PUT", "/auth/password", token, body);
    }

    private JSONObject login(String username, String password) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        body.put("password", password);
        body.put("rememberMe", false);
        return request("POST", "/auth/login", null, body);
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
}
