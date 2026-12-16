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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PublicMenuTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    JdbcTemplate jdbc;
    String admin;
    String reader;
    String unassigned;
    String operator;
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource("rbac-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
        unassigned = StpUtil.getStpLogic().createLoginSession(3L);
        operator = StpUtil.getStpLogic().createLoginSession(4L);
    }

    @Test
    void publicPageMenuIsVisibleToLoggedInUsersWithAncestorDirectoryAndPagePermission() throws Exception {
        Map<String, Object> directory = menu(0L, "公开专区", 1, null, null, 5);
        directory.put("isPublic", 0);
        assertCode(request("POST", "/menus", admin, directory), 200);
        long directoryId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE menu_name = '公开专区'", Long.class);

        jdbc.update("UPDATE sys_menu SET permission = NULL WHERE id = 3");

        Map<String, Object> page = menu(directoryId, "公开用户", 2, "reports/users", "user:list", 10);
        page.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, page), 200);
        long pageId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'reports/users'", Long.class);

        JSONObject info = request("POST", "/auth/info", unassigned, null);
        assertCode(info, 200);
        JSONObject data = info.getJSONObject("data");
        List<String> permissions = data.getJSONArray("permissions").toList(String.class);
        assertThat(permissions).containsExactly("user:list");
        JSONArray menus = data.getJSONArray("menus");
        assertThat(menus).hasSize(1);
        JSONObject directoryNode = menus.getJSONObject(0);
        assertThat(directoryNode.getLong("id")).isEqualTo(directoryId);
        JSONArray children = directoryNode.getJSONArray("children");
        assertThat(children).hasSize(1);
        assertThat(children.getJSONObject(0).getLong("id")).isEqualTo(pageId);
        assertThat(children.getJSONObject(0).getInt("isPublic")).isEqualTo(1);

        assertCode(request("GET", "/users/page", unassigned, null), 200);
        assertCode(request("GET", "/roles/page", unassigned, null), 403);
        assertCode(request("POST", "/users", unassigned, Map.of("username", "blocked")), 403);

        List<String> readerPermissions = request("POST", "/auth/info", reader, null)
                .getJSONObject("data").getJSONArray("permissions").toList(String.class);
        assertThat(readerPermissions).containsExactly("user:list");
    }

    @Test
    void publicExternalMenuIsVisibleButButtonPermissionsRemainAuthorized() throws Exception {
        Map<String, Object> external = menu(0L, "公开报表", 4, "https://example.com/report", "report:view", 50);
        external.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, external), 200);
        long externalId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'https://example.com/report'", Long.class);
        Map<String, Object> button = menu(externalId, "打开公开报表", 3, null, "report:open", 1);
        button.put("isPublic", 0);
        assertThat(request("POST", "/menus", admin, button).getInt("code")).isNotEqualTo(200);

        Map<String, Object> page = menu(0L, "公开入口", 2, "reports/entry", "report:page", 51);
        page.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, page), 200);
        long pageId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'reports/entry'", Long.class);
        Map<String, Object> pageButton = menu(pageId, "导出报表", 3, null, "report:open", 1);
        pageButton.put("isPublic", 0);
        assertCode(request("POST", "/menus", admin, pageButton), 200);

        JSONObject data = request("POST", "/auth/info", unassigned, null).getJSONObject("data");
        assertThat(data.getJSONArray("permissions").toList(String.class))
                .containsExactlyInAnyOrder("report:page", "report:view")
                .doesNotContain("report:open");
        assertThat(data.getJSONArray("menus").toString())
                .contains("公开报表", "https://example.com/report", "公开入口")
                .doesNotContain("系统管理", "角色管理", "菜单管理", "数据字典");
        assertCode(request("GET", "/users/page", unassigned, null), 403);
        assertCode(request("POST", "/users", unassigned, Map.of("username", "blocked")), 403);
    }

    @Test
    void disabledPublicMenuAndDisabledUserDoNotReceivePublicAccess() throws Exception {
        Map<String, Object> disabledPage = menu(0L, "公开页面", 2, "reports/disabled", "report:disabled", 52);
        disabledPage.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, disabledPage), 200);
        long pageId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'reports/disabled'", Long.class);

        Map<String, Object> hiddenPage = menu(0L, "公开页面", 2, "reports/disabled", "report:disabled", 52);
        hiddenPage.put("id", pageId);
        hiddenPage.put("isPublic", 1);
        hiddenPage.put("status", 0);
        assertCode(request("PUT", "/menus", admin, hiddenPage), 200);

        JSONObject disabledData = request("POST", "/auth/info", unassigned, null).getJSONObject("data");
        assertThat(disabledData.getJSONArray("permissions")).isEmpty();
        assertThat(disabledData.getJSONArray("menus")).isEmpty();
        assertCode(request("GET", "/users/page", unassigned, null), 403);

        hiddenPage.put("status", 1);
        assertCode(request("PUT", "/menus", admin, hiddenPage), 200);
        jdbc.update("UPDATE sys_user SET status = 0 WHERE id = 3");
        JSONObject disabledUserData = request("POST", "/auth/info", unassigned, null).getJSONObject("data");
        assertThat(disabledUserData.getJSONArray("permissions")).isEmpty();
        assertThat(disabledUserData.getJSONArray("menus")).isEmpty();
        assertCode(request("GET", "/users/page", unassigned, null), 403);
    }

    @Test
    void publicFlagIsValidatedAndLegacyPayloadKeepsExistingValue() throws Exception {
        Map<String, Object> directory = menu(0L, "公开目录", 1, null, null, 60);
        directory.put("isPublic", 1);
        assertThat(request("POST", "/menus", admin, directory).getInt("code")).isNotEqualTo(200);

        Map<String, Object> invalidButton = menu(3L, "公开按钮", 3, null, "user:public-button", 6);
        invalidButton.put("isPublic", 1);
        assertThat(request("POST", "/menus", admin, invalidButton).getInt("code")).isNotEqualTo(200);

        Map<String, Object> invalidValue = menu(0L, "非法公开值", 2, "reports/invalid-public", "invalid:list", 61);
        invalidValue.put("isPublic", 2);
        assertThat(request("POST", "/menus", admin, invalidValue).getInt("code")).isNotEqualTo(200);

        Map<String, Object> page = menu(0L, "公开页", 2, "reports/legacy", "report:legacy", 62);
        page.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, page), 200);
        long pageId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE route_path = 'reports/legacy'", Long.class);

        Map<String, Object> legacy = menu(0L, "公开页改名", 2, "reports/legacy", "report:legacy", 62);
        legacy.put("id", pageId);
        assertCode(request("PUT", "/menus", admin, legacy), 200);
        assertThat(jdbc.queryForObject("SELECT is_public FROM sys_menu WHERE id = ?", Integer.class, pageId))
                .isEqualTo(1);

        Map<String, Object> operatorCreate = menu(0L, "操作员菜单", 2, "reports/operator", "operator:list", 63);
        operatorCreate.put("isPublic", 1);
        assertCode(request("POST", "/menus", operator, operatorCreate), 403);
    }

    @Test
    void systemManagementMenusCannotBePublicAndMisconfiguredFlagsAreIgnored() throws Exception {
        Map<String, Object> systemPage = menu(2L, "用户管理", 2, "system/user", "user:list", 10);
        systemPage.put("id", 3L);
        systemPage.put("isPublic", 1);
        assertThat(request("PUT", "/menus", admin, systemPage).getInt("code")).isNotEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT is_public FROM sys_menu WHERE id = 3", Integer.class)).isZero();

        Map<String, Object> systemExternal = menu(2L, "系统外链", 4, "https://example.com/system", "system:view", 70);
        systemExternal.put("isPublic", 1);
        assertThat(request("POST", "/menus", admin, systemExternal).getInt("code")).isNotEqualTo(200);

        Map<String, Object> customUnderSystem = menu(2L, "系统自定义页", 2, "reports/under-system", "report:under", 71);
        customUnderSystem.put("isPublic", 1);
        assertThat(request("POST", "/menus", admin, customUnderSystem).getInt("code")).isNotEqualTo(200);

        jdbc.update("UPDATE sys_menu SET is_public = 1 WHERE id = 3");
        JSONObject data = request("POST", "/auth/info", unassigned, null).getJSONObject("data");
        assertThat(data.getJSONArray("permissions")).isEmpty();
        assertThat(data.getJSONArray("menus")).isEmpty();
        assertCode(request("GET", "/users/page", unassigned, null), 403);

        JSONObject adminInfo = request("POST", "/auth/info", admin, null).getJSONObject("data");
        assertThat(adminInfo.getJSONArray("menus").toString()).contains("系统管理", "用户管理", "角色管理", "菜单管理");
    }

    @Test
    void grantTreeExposesPublicFlagAndLegacyRoleGrantsRemainCompatible() throws Exception {
        Map<String, Object> page = menu(0L, "公开授权页", 2, "reports/grant", "report:grant", 64);
        page.put("isPublic", 1);
        assertCode(request("POST", "/menus", admin, page), 200);

        JSONObject grantTree = request("GET", "/menus/grant-tree", admin, null);
        assertCode(grantTree, 200);
        assertThat(grantTree.getStr("data")).contains("\"isPublic\":1").contains("report:grant");

        JSONObject granted = request("GET", "/roles/2/menus", admin, null);
        assertCode(granted, 200);
        assertThat(granted.getJSONObject("data").getJSONArray("menuIds").toList(Long.class))
                .containsExactly(2L, 3L);
        assertCode(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(2, 3, 8), "version", 0)), 200);

        JSONObject adminInfo = request("POST", "/auth/info", admin, null).getJSONObject("data");
        assertThat(adminInfo.getJSONArray("menus").toString()).contains("角色管理", "菜单管理");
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
