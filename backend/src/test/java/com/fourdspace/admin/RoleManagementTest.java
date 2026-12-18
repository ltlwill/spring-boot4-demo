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
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RoleManagementTest {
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
    void rolesAreLoadedForTheActualUserInsteadOfGrantingEveryoneAdmin() throws Exception {
        JSONObject info = request("POST", "/auth/info", reader, null).getJSONObject("data");
        assertThat(info.getJSONArray("roles").toList(String.class)).containsExactly("reader");
        assertThat(info.getJSONArray("permissions").toList(String.class)).containsExactly("user:list");
        assertThat(request("POST", "/auth/info", unassigned, null).getJSONObject("data")
                .getJSONArray("permissions")).isEmpty();
    }

    @Test
    void authenticationAndPermissionChecksProtectTheRoleEndpoints() throws Exception {
        assertCode(request("GET", "/roles/page", null, null), 401);
        assertCode(request("GET", "/roles/page", reader, null), 403);
        assertCode(request("POST", "/roles", reader, role("auditor", "审计角色")), 403);
        assertCode(request("PUT", "/roles/2/menus", reader,
                Map.of("menuIds", List.of(6), "version", 0)), 403);
        assertCode(request("PUT", "/users/3/roles", reader, Map.of("roleIds", List.of(1), "version", 0)), 403);
    }

    @Test
    void roleCrudSupportsFiltersPaginationAndOptimisticLocking() throws Exception {
        assertCode(request("POST", "/roles", admin, role("auditor", "审计角色")), 200);
        JSONObject page = request("GET", "/roles/page?current=1&size=10&roleCode=audit&status=1", admin, null)
                .getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        JSONObject item = page.getJSONArray("records").getJSONObject(0);
        long id = item.getLong("id");
        Map<String, Object> update = role("auditor", "修改后的角色");
        update.put("id", id);
        update.put("version", item.getInt("version"));
        update.put("status", 0);
        assertCode(request("PUT", "/roles", admin, update), 200);
        assertThat(request("PUT", "/roles", admin, update).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/roles/page?roleCode=audit&status=1", admin, null)
                .getJSONObject("data").getLong("total")).isZero();
        assertCode(request("DELETE", "/roles/" + id, admin, null), 200);
        assertThat(request("GET", "/roles/page?roleCode=audit", admin, null)
                .getJSONObject("data").getLong("total")).isZero();
    }

    @Test
    void duplicateCodesInvalidFieldsAndMissingRolesAreRejected() throws Exception {
        assertCode(request("GET", "/roles/page", admin, null), 200);
        assertThat(request("POST", "/roles", admin, role("reader", "重复角色")).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/roles", admin, role("bad code", "非法编码")).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/roles", admin, role("empty", "  ")).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/roles/page?size=0", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("DELETE", "/roles/99999", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/roles/99999/menus", admin,
                Map.of("menuIds", List.of(), "version", 0)).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void rolePermissionsAndUserAssignmentsTakeEffectWithoutLoggingInAgain() throws Exception {
        assertCode(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(3, 8), "version", 0)), 200);
        assertCode(request("GET", "/roles/page", reader, null), 200);
        assertCode(request("PUT", "/users/3/roles", admin, Map.of("roleIds", List.of(2, 3), "version", 0)), 200);
        List<String> permissions = request("POST", "/auth/info", unassigned, null).getJSONObject("data")
                .getJSONArray("permissions").toList(String.class);
        assertThat(permissions).contains("user:list", "role:list", "role:add", "role:grant").doesNotHaveDuplicates();
        assertCode(request("PUT", "/users/3/roles", admin, Map.of("roleIds", List.of(), "version", 1)), 200);
        assertCode(request("GET", "/roles/page", unassigned, null), 403);
        assertThat(request("GET", "/users/3/roles", admin, null).getJSONObject("data").getJSONArray("roleIds")).isEmpty();
    }

    @Test
    void disablingRolesAndUsersImmediatelyRemovesTheirPermissions() throws Exception {
        Map<String, Object> update = role("reader", "只读角色");
        update.put("id", 2);
        update.put("version", 0);
        update.put("status", 0);
        assertCode(request("PUT", "/roles", admin, update), 200);
        assertCode(request("GET", "/users/page", reader, null), 403);
        jdbc.update("UPDATE sys_user SET status = 0 WHERE id = 4");
        assertCode(request("GET", "/roles/page", operator, null), 403);
    }

    @Test
    void reservedAdminRoleAccountAndBindingCannotBeRemovedOrDisabled() throws Exception {
        assertThat(request("DELETE", "/roles/1", admin, null).getInt("code")).isNotEqualTo(200);
        Map<String, Object> update = role("admin", "管理员");
        update.put("id", 1);
        update.put("version", 0);
        update.put("status", 0);
        assertThat(request("PUT", "/roles", admin, update).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/roles/1/menus", admin,
                Map.of("menuIds", List.of(), "version", 0)).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/users/1/roles", admin,
                Map.of("roleIds", List.of(2), "version", 0)).getInt("code")).isNotEqualTo(200);
        assertThat(request("DELETE", "/users/1", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/users", admin,
                Map.of("id", 1, "username", "admin", "status", 0, "version", 0)).getInt("code")).isNotEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM sys_user WHERE id = 1", Integer.class)).isEqualTo(1);
        assertCode(request("GET", "/roles/page", admin, null), 200);
    }

    @Test
    void invalidOrStaleAssignmentsDoNotPartiallyOverwriteExistingBindings() throws Exception {
        assertThat(request("PUT", "/users/2/roles", admin,
                Map.of("roleIds", List.of(3, 99999), "version", 0)).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/users/2/roles", admin,
                Map.of("roleIds", List.of(4), "version", 0)).getInt("code")).isNotEqualTo(200);
        JSONObject bindings = request("GET", "/users/2/roles", admin, null);
        assertCode(bindings, 200);
        assertThat(bindings.getJSONObject("data").getJSONArray("roleIds").toList(Long.class)).containsExactly(2L);
        assertCode(request("PUT", "/users/2/roles", admin,
                Map.of("roleIds", List.of(2, 3), "version", 0)), 200);
        assertThat(request("PUT", "/users/2/roles", admin,
                Map.of("roleIds", List.of(), "version", 0)).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void invalidMenusAndStaleAuthorizationAreRejectedAtomically() throws Exception {
        assertThat(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(99999, 3), "version", 0)).getInt("code")).isNotEqualTo(200);
        JSONObject granted = request("GET", "/roles/2/menus", admin, null);
        assertCode(granted, 200);
        assertThat(granted.getJSONObject("data").getJSONArray("menuIds").toList(Long.class)).containsExactly(2L, 3L);
        assertCode(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(3), "version", 0)), 200);
        assertThat(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(), "version", 0)).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void delegatedManagersCannotGrantOrAcquirePermissionsTheyDoNotHave() throws Exception {
        assertCode(request("PUT", "/roles/2/menus", operator,
                Map.of("menuIds", List.of(6), "version", 0)), 403);
        assertCode(request("PUT", "/users/4/roles", operator,
                Map.of("roleIds", List.of(1, 3), "version", 0)), 403);
        assertCode(request("PUT", "/users/1/roles", operator,
                Map.of("roleIds", List.of(1, 2), "version", 0)), 403);
        assertCode(request("PUT", "/roles/4/menus", operator,
                Map.of("menuIds", List.of(3), "version", 0)), 403);
        JSONObject granted = request("GET", "/roles/2/menus", admin, null);
        assertCode(granted, 200);
        assertThat(granted.getJSONObject("data").getJSONArray("menuIds").toList(Long.class)).containsExactly(2L, 3L);
    }

    @Test
    void usedRolesCannotBeDeletedAndRemovingUsersCleansBindings() throws Exception {
        assertThat(request("DELETE", "/roles/2", admin, null).getInt("code")).isNotEqualTo(200);
        assertCode(request("DELETE", "/users/2", admin, null), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = 2", Long.class)).isZero();
        assertCode(request("GET", "/users/page", reader, null), 403);
        assertCode(request("DELETE", "/roles/2", admin, null), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 2", Long.class)).isZero();
    }

    @Test
    void userUpdatesCannotMassAssignProtectedFields() throws Exception {
        assertCode(request("PUT", "/users", admin,
                Map.of("id", 2, "username", "hijacked", "nickname", "新昵称", "status", 1,
                        "version", 0, "deleted", 1)), 200);
        assertThat(jdbc.queryForObject("SELECT username FROM sys_user WHERE id = 2", String.class)).isEqualTo("reader");
        assertThat(jdbc.queryForObject("SELECT deleted FROM sys_user WHERE id = 2", Integer.class)).isZero();
    }

    @Test
    void grantTreeAndRoleMenusProvideTheAssignmentContract() throws Exception {
        JSONObject tree = request("GET", "/menus/grant-tree", admin, null);
        assertCode(tree, 200);
        assertThat(tree.getJSONArray("data").size()).isEqualTo(2);
        assertThat(tree.getStr("data")).contains("user:assign-role", "menu:delete", "role:grant");
        JSONObject granted = request("GET", "/roles/2/menus", admin, null);
        assertCode(granted, 200);
        assertThat(granted.getJSONObject("data").getJSONArray("menuIds").toList(Long.class)).containsExactly(2L, 3L);
        assertCode(request("GET", "/roles/options", operator, null), 200);
        assertCode(request("GET", "/roles/options", reader, null), 403);
    }

    @Test
    void menuCrudEnforcesHierarchyAndBuiltinProtection() throws Exception {
        Map<String, Object> directory = menu(0L, "报表", 1, null, null, 40);
        assertCode(request("POST", "/menus", admin, directory), 200);
        long rootId = jdbc.queryForObject("SELECT id FROM sys_menu WHERE menu_name = '报表'", Long.class);
        Map<String, Object> page = menu(rootId, "统计", 2, "report/stat", "report:list", 10);
        assertCode(request("POST", "/menus", admin, page), 200);
        long pageId = jdbc.queryForObject("SELECT id FROM sys_menu WHERE route_path = 'report/stat'", Long.class);
        assertThat(request("POST", "/menus", admin,
                menu(pageId, "重复权限", 3, null, "report:list", 1)).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/menus", admin,
                menu(rootId, "目录下的按钮", 3, null, "report:export", 1)).getInt("code")).isNotEqualTo(200);
        assertThat(request("DELETE", "/menus/1", admin, null).getInt("code")).isNotEqualTo(200);
        Map<String, Object> pinned = menu(2L, "用户管理", 2, "system/user", "user:list", 10);
        pinned.put("id", 3L);
        pinned.put("menuType", 1);
        assertThat(request("PUT", "/menus", admin, pinned).getInt("code")).isNotEqualTo(200);
        pinned.put("menuType", 2);
        pinned.put("menuName", "用户与账号");
        assertCode(request("PUT", "/menus", admin, pinned), 200);
        assertThat(request("DELETE", "/menus/" + rootId, admin, null).getInt("code")).isNotEqualTo(200);
        assertCode(request("DELETE", "/menus/" + pageId, admin, null), 200);
        assertCode(request("DELETE", "/menus/" + rootId, admin, null), 200);
        assertThat(request("GET", "/menus/tree", reader, null).getInt("code")).isEqualTo(403);
    }

    @Test
    void accountLoginValidatesDatabasePasswordsAndUpgradesLegacyPlaintext() throws Exception {
        assertThat(request("POST", "/auth/login", null,
                Map.of("username", "reader", "password", "wrong-pass")).getInt("code")).isNotEqualTo(200);
        JSONObject ok = request("POST", "/auth/login", null, Map.of("username", "reader", "password", "reader-pass"));
        assertCode(ok, 200);
        assertThat(ok.getJSONObject("data").getStr("loginId")).isEqualTo("2");
        assertThat(jdbc.queryForObject("SELECT password FROM sys_user WHERE id = 2", String.class)).startsWith("$2");
        assertCode(request("POST", "/auth/login", null, Map.of("username", "admin", "password", "123456")), 200);
        assertThat(request("POST", "/auth/login", null,
                Map.of("username", "operator", "password", "anything")).getInt("code")).isNotEqualTo(200);
        JSONObject info = request("POST", "/auth/info", admin, null).getJSONObject("data");
        assertThat(info.getStr("username")).isEqualTo("admin");
        assertThat(info.getStr("nickname")).isEqualTo("管理员");
    }

    @Test
    void passwordResetRequiresPermissionAndReplacesTheStoredHash() throws Exception {
        assertCode(request("PUT", "/users/2/password", reader, Map.of("password", "newpass1")), 403);
        assertThat(request("PUT", "/users/2/password", admin, Map.of("password", "123")).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/users/2/password", admin, Map.of("password", "abcdef")).getInt("code")).isNotEqualTo(200);
        assertThat(request("PUT", "/users/2/password", admin, Map.of("password", "123456")).getInt("code")).isNotEqualTo(200);
        assertCode(request("PUT", "/users/2/password", admin, Map.of("password", "newpass1")), 200);
        assertThat(jdbc.queryForObject("SELECT password FROM sys_user WHERE id = 2", String.class)).startsWith("$2");
        assertCode(request("POST", "/auth/login", null, Map.of("username", "reader", "password", "newpass1")), 200);
        assertThat(request("PUT", "/users/99999/password", admin,
                Map.of("password", "newpass1")).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void freshSchemaIsRepeatableAndIncludesAdminMenuAuthorization() throws Exception {
        jdbc.execute("DROP TABLE sys_role_menu");
        jdbc.execute("DROP TABLE sys_menu");
        jdbc.execute("DROP TABLE sys_user_role");
        jdbc.execute("DROP TABLE sys_role");
        jdbc.execute("DROP TABLE sys_user");
        ResourceDatabasePopulator schema = new ResourceDatabasePopulator(new FileSystemResource("../docs/db/schema-mysql.sql"));
        schema.setSqlScriptEncoding("UTF-8");
        schema.execute(dataSource);
        schema.execute(dataSource);
        jdbc.execute("ALTER TABLE sys_user ADD COLUMN dept_id BIGINT DEFAULT NULL");
        assertCode(request("GET", "/roles/page", admin, null), 200);
        assertThat(request("POST", "/auth/info", admin, null).getJSONObject("data")
                .getJSONArray("permissions").toList(String.class))
                .contains("role:grant", "user:assign-role", "menu:delete");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu", Long.class)).isEqualTo(21L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1", Long.class)).isEqualTo(21L);
    }

    @Test
    void deletedRoleCodesCanBeReusedWithoutRestoringOldGrants() throws Exception {
        assertCode(request("POST", "/roles", admin, role("reusable", "可复用")), 200);
        long oldId = jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code = 'reusable' AND deleted = 0", Long.class);
        assertCode(request("PUT", "/roles/" + oldId + "/menus", admin,
                Map.of("menuIds", List.of(6), "version", 0)), 200);
        assertCode(request("DELETE", "/roles/" + oldId, admin, null), 200);
        assertCode(request("POST", "/roles", admin, role("reusable", "新的角色")), 200);
        long newId = jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code = 'reusable' AND deleted = 0", Long.class);
        assertThat(newId).isNotEqualTo(oldId);
        assertThat(request("GET", "/roles/" + newId + "/menus", admin, null)
                .getJSONObject("data").getJSONArray("menuIds")).isEmpty();
    }

    @Test
    void concurrentAssignmentsUseVersionChecksRatherThanSilentlyOverwriting() throws Exception {
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> request("PUT", "/users/3/roles", admin,
                    Map.of("roleIds", List.of(2), "version", 0)));
            var second = executor.submit(() -> request("PUT", "/users/3/roles", admin,
                    Map.of("roleIds", List.of(3), "version", 0)));
            List<Integer> codes = List.of(first.get().getInt("code"), second.get().getInt("code"));
            assertThat(codes.stream().filter(code -> code == 200).count()).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT version FROM sys_user WHERE id = 3", Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForList("SELECT role_id FROM sys_user_role WHERE user_id = 3", Long.class)).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void unexpectedBackendFailuresDoNotExposeSqlOrImplementationDetails() throws Exception {
        jdbc.execute("DROP TABLE sys_menu");
        JSONObject response = request("GET", "/roles/page", admin, null);
        assertThat(response.getInt("code")).isEqualTo(500);
        assertThat(response.getStr("message")).doesNotContain("SELECT", "sys_menu", "SQLException", "mapper", "SQL");
    }

    @Test
    void permissionChangesRefreshTheRoleModificationTime() throws Exception {
        jdbc.update("UPDATE sys_role SET update_time = '2020-01-01 00:00:00' WHERE id = 2");
        assertCode(request("PUT", "/roles/2/menus", admin,
                Map.of("menuIds", List.of(3), "version", 0)), 200);
        assertThat(jdbc.queryForObject("SELECT update_time FROM sys_role WHERE id = 2", java.time.LocalDateTime.class))
                .isAfter(java.time.LocalDateTime.of(2020, 1, 1, 0, 0));
    }

    private Map<String, Object> menu(Long parentId, String name, int type, String routePath, String permission, int sortOrder) {
        Map<String, Object> data = new java.util.HashMap<>();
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

    private Map<String, Object> role(String code, String name) {
        return new java.util.HashMap<>(Map.of("roleCode", code, "roleName", name, "status", 1,
                "sortOrder", 0, "remark", "测试角色"));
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
