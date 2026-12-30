package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.audit.LoginAuthType;
import com.fourdspace.admin.service.system.online.OnlineSessionService;
import cn.dev33.satoken.servlet.util.SaTokenContextJakartaServletUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
class OnlineSessionTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    OnlineSessionService onlineSessionService;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(
                new ClassPathResource("rbac-fixture.sql"),
                new ClassPathResource("config-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        List<String> tokens = StpUtil.searchTokenValue("", 0, -1, true);
        if (tokens != null) {
            String prefix = StpUtil.getStpLogic().splicingKeyTokenValue("");
            for (String key : tokens) {
                String token = key.startsWith(prefix) ? key.substring(prefix.length()) : key;
                if (!token.isBlank()) {
                    StpUtil.logoutByTokenValue(token);
                }
            }
        }
    }

    @Test
    void endpointsRequireLoginAndPermissions() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        String reader = StpUtil.getStpLogic().createLoginSession(2L);

        assertThat(codeOf(getJson("/online/sessions?current=1&size=10", null))).isEqualTo(401);
        assertThat(codeOf(getJson("/online/sessions?current=1&size=10", reader))).isEqualTo(403);
        assertThat(codeOf(deleteJson("/online/sessions/" + DigestUtil.sha256Hex(admin), reader))).isEqualTo(403);
        assertThat(codeOf(deleteJson("/online/users/4/sessions", reader))).isEqualTo(403);

        JSONObject page = getJson("/online/sessions?current=1&size=10", admin);
        assertThat(page.getInt("code")).isEqualTo(200);
        assertThat(page.getJSONObject("data").getLong("total")).isEqualTo(2L);
        assertThat(deleteJson("/online/sessions/" + DigestUtil.sha256Hex(admin), admin).getInt("code"))
                .isNotEqualTo(200);
    }

    @Test
    void listsSessionsWithDigestOnlyAndPasswordLoginMetadata() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        String oldToken = StpUtil.getStpLogic().createLoginSession(3L);
        String agent = "OnlineSessionTest-Agent/1.0";
        JSONObject loginResponse = loginReader(agent);
        assertThat(loginResponse.getInt("code")).isEqualTo(200);
        String readerToken = loginResponse.getJSONObject("data").getStr("tokenValue");
        assertThat(readerToken).isNotBlank();

        String raw = rawRequest("GET", "/online/sessions?current=1&size=100", admin, null, null);
        assertThat(raw.contains(admin)).isFalse();
        assertThat(raw.contains(readerToken)).isFalse();
        assertThat(raw.contains(oldToken)).isFalse();
        JSONObject page = JSONUtil.parseObj(raw);
        assertThat(page.getInt("code")).isEqualTo(200);
        JSONArray records = page.getJSONObject("data").getJSONArray("records");
        assertThat(records).isNotEmpty();
        assertThat(records.getJSONObject(0).getBool("current")).isTrue();

        JSONObject readerSession = records.stream()
                .map(JSONObject.class::cast)
                .filter(item -> Long.valueOf(2L).equals(item.getLong("userId")))
                .findFirst().orElseThrow();
        assertThat(readerSession.getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(readerToken));
        assertThat(readerSession.getBool("current")).isFalse();
        assertThat(readerSession.getInt("authType")).isEqualTo(LoginAuthType.PASSWORD.getCode());
        assertThat(readerSession.getStr("userAgent")).isEqualTo(agent);
        assertThat(readerSession.getStr("loginIp")).isNotBlank();
        assertThat(readerSession.getStr("loginTime")).isNotBlank();
        assertThat(readerSession.getStr("expireTime")).isNotBlank();

        JSONObject oldSession = records.stream()
                .map(JSONObject.class::cast)
                .filter(item -> Long.valueOf(3L).equals(item.getLong("userId")))
                .findFirst().orElseThrow();
        assertThat(oldSession.getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(oldToken));
        assertThat(oldSession.isNull("loginIp")).isTrue();
        assertThat(oldSession.isNull("userAgent")).isTrue();
        assertThat(oldSession.isNull("loginTime")).isTrue();
        assertThat(oldSession.isNull("authType")).isTrue();

        JSONObject byUsername = getJson("/online/sessions?current=1&size=10&username=READ", admin);
        assertThat(byUsername.getJSONObject("data").getLong("total")).isEqualTo(1L);
        assertThat(byUsername.getJSONObject("data").getJSONArray("records").getJSONObject(0).getStr("username"))
                .isEqualTo("reader");

        String ip = readerSession.getStr("loginIp");
        JSONObject byIp = getJson("/online/sessions?current=1&size=10&ip=" + ip, admin);
        assertThat(byIp.getJSONObject("data").getLong("total")).isEqualTo(1L);
        JSONObject noIp = getJson("/online/sessions?current=1&size=10&ip=203.0.113.9", admin);
        assertThat(noIp.getJSONObject("data").getLong("total")).isEqualTo(0L);
    }

    @Test
    void recordsWeComLoginMetadata() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        String wecomToken = StpUtil.getStpLogic().createLoginSession(4L);
        MockHttpServletRequest mockRequest = new MockHttpServletRequest();
        mockRequest.addHeader(StpUtil.getTokenName(), wecomToken);
        mockRequest.addHeader("User-Agent", "WeCom-Agent/2.0");
        mockRequest.setRemoteAddr("10.1.2.3");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(mockRequest));
        SaTokenContextJakartaServletUtil.setContext(mockRequest, new MockHttpServletResponse());
        try {
            onlineSessionService.recordLoginMetadata(LoginAuthType.WECOM);
        } finally {
            SaTokenContextJakartaServletUtil.clearContext();
            RequestContextHolder.resetRequestAttributes();
        }

        JSONObject page = getJson("/online/sessions?current=1&size=10&username=operator", admin);
        assertThat(page.getInt("code")).isEqualTo(200);
        JSONArray records = page.getJSONObject("data").getJSONArray("records");
        assertThat(records).hasSize(1);
        JSONObject session = records.getJSONObject(0);
        assertThat(session.getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(wecomToken));
        assertThat(session.getInt("authType")).isEqualTo(LoginAuthType.WECOM.getCode());
        assertThat(session.getStr("loginIp")).isEqualTo("10.1.2.3");
        assertThat(session.getStr("userAgent")).isEqualTo("WeCom-Agent/2.0");
        assertThat(session.getStr("loginTime")).isNotBlank();
    }

    @Test
    void aggregatesMultipleSessionsPerUserIntoOneRow() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        StpUtil.getStpLogic().createLoginSession(1L);
        StpUtil.getStpLogic().createLoginSession(1L);

        JSONObject page = getJson("/online/sessions?current=1&size=10", admin);
        assertThat(page.getInt("code")).isEqualTo(200);
        JSONObject data = page.getJSONObject("data");
        assertThat(data.getLong("total")).isEqualTo(1L);
        JSONArray records = data.getJSONArray("records");
        assertThat(records).hasSize(1);
        JSONObject adminSession = records.getJSONObject(0);
        assertThat(adminSession.getLong("userId")).isEqualTo(1L);
        assertThat(adminSession.getStr("username")).isEqualTo("admin");
        assertThat(adminSession.getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(admin));
        assertThat(adminSession.getBool("current")).isTrue();
        assertThat(adminSession.getInt("sessionCount")).isEqualTo(3);
    }

    @Test
    void kicksOutSingleSessionAndProtectsCurrentSession() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        String first = StpUtil.getStpLogic().createLoginSession(4L);
        String second = StpUtil.getStpLogic().createLoginSession(4L);

        JSONObject page = getJson("/online/sessions?current=1&size=10&username=operator", admin);
        JSONArray records = page.getJSONObject("data").getJSONArray("records");
        assertThat(records).hasSize(1);
        assertThat(records.getJSONObject(0).getInt("sessionCount")).isEqualTo(2);

        String firstDigest = DigestUtil.sha256Hex(first);
        JSONObject kick = deleteJson("/online/sessions/" + firstDigest, admin);
        assertThat(kick.getInt("code")).isEqualTo(200);
        assertThat(kick.getBool("data")).isTrue();

        assertThat(request("POST", "/auth/info", first, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/auth/info", second, null).getInt("code")).isEqualTo(200);
        assertThat(deleteJson("/online/sessions/" + firstDigest, admin).getInt("code")).isNotEqualTo(200);

        JSONArray remaining = getJson("/online/sessions?current=1&size=10&username=operator", admin)
                .getJSONObject("data").getJSONArray("records");
        assertThat(remaining).hasSize(1);
        assertThat(remaining.getJSONObject(0).getInt("sessionCount")).isEqualTo(1);
        assertThat(remaining.getJSONObject(0).getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(second));

        JSONObject kickCurrent = deleteJson("/online/sessions/" + DigestUtil.sha256Hex(admin), admin);
        assertThat(kickCurrent.getInt("code")).isNotEqualTo(200);
        assertThat(kickCurrent.getStr("message")).contains("不能强制下线当前会话");
        assertThat(request("POST", "/auth/info", admin, null).getInt("code")).isEqualTo(200);
    }

    @Test
    void kicksOutAllSessionsOfTargetUser() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        String first = StpUtil.getStpLogic().createLoginSession(4L);
        String second = StpUtil.getStpLogic().createLoginSession(4L);

        JSONObject kick = deleteJson("/online/users/4/sessions", admin);
        assertThat(kick.getInt("code")).isEqualTo(200);
        assertThat(kick.getInt("data")).isEqualTo(2);

        assertThat(request("POST", "/auth/info", first, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/auth/info", second, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/auth/info", admin, null).getInt("code")).isEqualTo(200);

        JSONObject again = deleteJson("/online/users/4/sessions", admin);
        assertThat(again.getInt("code")).isNotEqualTo(200);
        assertThat(again.getStr("message")).contains("没有在线会话");

        JSONObject kickSelf = deleteJson("/online/users/1/sessions", admin);
        assertThat(kickSelf.getInt("code")).isNotEqualTo(200);
        assertThat(kickSelf.getStr("message")).contains("不能强制下线当前登录用户");
        assertThat(request("POST", "/auth/info", admin, null).getInt("code")).isEqualTo(200);
    }

    @Test
    void passwordChangeClearsOtherSessionsFromOnlineList() throws Exception {
        String admin = StpUtil.getStpLogic().createLoginSession(1L);
        JSONObject loginResponse = loginReader("OnlineSessionTest-Agent/2.0");
        assertThat(loginResponse.getInt("code")).isEqualTo(200);
        String currentToken = loginResponse.getJSONObject("data").getStr("tokenValue");
        String otherToken = StpUtil.getStpLogic().createLoginSession(2L);

        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", "reader-pass");
        body.put("newPassword", "newpass88");
        assertThat(request("PUT", "/auth/password", currentToken, body).getInt("code")).isEqualTo(200);

        JSONObject page = getJson("/online/sessions?current=1&size=10&username=reader", admin);
        JSONArray records = page.getJSONObject("data").getJSONArray("records");
        assertThat(records).hasSize(1);
        assertThat(records.getJSONObject(0).getStr("sessionId")).isEqualTo(DigestUtil.sha256Hex(currentToken));
        assertThat(records.getJSONObject(0).getStr("sessionId")).isNotEqualTo(DigestUtil.sha256Hex(otherToken));
        assertThat(request("POST", "/auth/info", otherToken, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/auth/info", currentToken, null).getInt("code")).isEqualTo(200);
    }

    private JSONObject loginReader(String userAgent) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("username", "reader");
        body.put("password", "reader-pass");
        body.put("rememberMe", false);
        return JSONUtil.parseObj(rawRequest("POST", "/auth/login", null, body, Map.of("User-Agent", userAgent)));
    }

    private JSONObject getJson(String path, String token) throws Exception {
        return JSONUtil.parseObj(rawRequest("GET", path, token, null, null));
    }

    private JSONObject deleteJson(String path, String token) throws Exception {
        return JSONUtil.parseObj(rawRequest("DELETE", path, token, null, null));
    }

    private int codeOf(JSONObject response) {
        return response.getInt("code");
    }

    private JSONObject request(String method, String path, String token, Object body) throws Exception {
        return JSONUtil.parseObj(rawRequest(method, path, token, body, null));
    }

    private String rawRequest(String method, String path, String token, Object body,
                              Map<String, String> headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        if (headers != null) {
            headers.forEach(builder::header);
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString()).body();
    }
}
