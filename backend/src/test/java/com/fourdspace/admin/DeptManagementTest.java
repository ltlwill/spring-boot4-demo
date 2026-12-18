package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.fourdspace.admin.dto.system.user.UserExportRow;
import com.fourdspace.admin.dto.system.user.UserImportRow;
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
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DeptManagementTest {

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
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(
                new ClassPathResource("rbac-fixture.sql"),
                new ClassPathResource("config-fixture.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void deptEndpointsRequireLoginAndPermissions() throws Exception {
        assertCode(request("GET", "/depts/tree", null, null), 401);
        assertCode(request("GET", "/depts/tree", reader, null), 403);
        assertCode(request("POST", "/depts", reader, deptBody(null, 0L, "test_a", "测试部", 1, 1, null)), 403);
        assertCode(request("PUT", "/depts", reader, deptBody(1L, 0L, "test_a", "测试部", 1, 1, null, 0)), 403);
        assertCode(request("DELETE", "/depts/1", reader, null), 403);

        assertCode(request("GET", "/depts/options", reader, null), 200);
        assertCode(request("GET", "/depts/tree", admin, null), 200);
        assertCode(request("GET", "/depts/options", admin, null), 200);
    }

    @Test
    void deptCrudTreeValidationAndProtection() throws Exception {
        JSONObject root = request("POST", "/depts", admin,
                deptBody(null, 0L, "HQ", "总部", 2, 1, "根部门"));
        assertCode(root, 200);
        long rootId = deptIdByCode("HQ");

        JSONObject child = request("POST", "/depts", admin,
                deptBody(null, rootId, "RD", "研发部", 1, 1, null));
        assertCode(child, 200);
        long rdId = deptIdByCode("RD");

        JSONObject duplicate = request("POST", "/depts", admin,
                deptBody(null, 0L, "rd", "重复编码", 1, 1, null));
        assertThat(duplicate.getInt("code")).isNotEqualTo(200);
        assertThat(duplicate.getStr("message")).contains("部门编码已存在");

        JSONObject invalidCode = request("POST", "/depts", admin,
                deptBody(null, 0L, "中文!", "非法编码", 1, 1, null));
        assertCode(invalidCode, 400);

        JSONObject tree = request("GET", "/depts/tree", admin, null);
        assertCode(tree, 200);
        JSONArray roots = tree.getJSONArray("data");
        JSONObject rootNode = roots.stream().map(JSONObject.class::cast)
                .filter(node -> "HQ".equals(node.getStr("deptCode"))).findFirst().orElseThrow();
        assertThat(rootNode.getStr("ancestors")).isEqualTo("0,");
        assertThat(rootNode.getJSONArray("children")).hasSize(1);
        assertThat(rootNode.getJSONArray("children").getJSONObject(0).getStr("deptCode")).isEqualTo("RD");

        JSONObject update = request("PUT", "/depts", admin,
                deptBody(rdId, rootId, "RD", "研发中心", 5, 1, "改名", 0));
        assertCode(update, 200);
        Map<String, Object> rdRow = jdbc.queryForMap("SELECT * FROM sys_dept WHERE id = ?", rdId);
        assertThat(rdRow.get("dept_name")).isEqualTo("研发中心");
        assertThat(((Number) rdRow.get("version")).intValue()).isEqualTo(1);
        assertThat(((Number) rdRow.get("sort_order")).intValue()).isEqualTo(5);

        JSONObject stale = request("PUT", "/depts", admin,
                deptBody(rdId, rootId, "RD", "旧版本", 5, 1, null, 0));
        assertThat(stale.getInt("code")).isNotEqualTo(200);
        assertThat(stale.getStr("message")).contains("数据已变更");

        JSONObject deleteRoot = request("DELETE", "/depts/" + rootId, admin, null);
        assertThat(deleteRoot.getInt("code")).isNotEqualTo(200);
        assertThat(deleteRoot.getStr("message")).contains("根部门不能删除");

        JSONObject deleteParent = request("DELETE", "/depts/" + rootId, admin, null);
        assertThat(deleteParent.getInt("code")).isNotEqualTo(200);

        JSONObject disableRoot = request("PUT", "/depts", admin,
                deptBody(rootId, 0L, "HQ", "总部", 2, 0, null, 0));
        assertThat(disableRoot.getInt("code")).isNotEqualTo(200);
        assertThat(disableRoot.getStr("message")).contains("根部门不能禁用");

        jdbc.update("UPDATE sys_user SET dept_id = ? WHERE id = 2", rdId);
        JSONObject deleteWithUser = request("DELETE", "/depts/" + rdId, admin, null);
        assertThat(deleteWithUser.getInt("code")).isNotEqualTo(200);
        assertThat(deleteWithUser.getStr("message")).contains("存在用户");
        jdbc.update("UPDATE sys_user SET dept_id = NULL WHERE id = 2");

        JSONObject deleteChild = request("DELETE", "/depts/" + rdId, admin, null);
        assertCode(deleteChild, 200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM sys_dept WHERE id = ?", Long.class, rdId))
                .isEqualTo(rdId);

        JSONObject deleteEmptyRoot = request("DELETE", "/depts/" + rootId, admin, null);
        assertThat(deleteEmptyRoot.getStr("message")).contains("根部门不能删除");

        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '部门管理' AND action = '新增部门'",
                Long.class) >= 1, "新增部门");
        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '部门管理' AND action = '修改部门'",
                Long.class) >= 1, "修改部门");
        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '部门管理' AND action = '删除部门'",
                Long.class) >= 1, "删除部门");
    }

    @Test
    void deptMoveMaintainsAncestorsPreventsCyclesAndDisabledParent() throws Exception {
        assertCode(request("POST", "/depts", admin, deptBody(null, 0L, "A", "总部A", 1, 1, null)), 200);
        long a = deptIdByCode("A");
        assertCode(request("POST", "/depts", admin, deptBody(null, 0L, "B", "总部B", 2, 1, null)), 200);
        long b = deptIdByCode("B");
        assertCode(request("POST", "/depts", admin, deptBody(null, a, "A1", "子部门1", 1, 1, null)), 200);
        long a1 = deptIdByCode("A1");
        assertCode(request("POST", "/depts", admin, deptBody(null, a1, "A11", "孙部门1", 1, 1, null)), 200);
        long a11 = deptIdByCode("A11");
        assertThat(ancestorsOf(a11)).isEqualTo("0," + a + "," + a1 + ",");

        JSONObject toSelf = request("PUT", "/depts", admin,
                deptBody(a1, a1, "A1", "子部门1", 1, 1, null, 0));
        assertThat(toSelf.getInt("code")).isNotEqualTo(200);
        assertThat(toSelf.getStr("message")).contains("自身或其下级");

        JSONObject toChild = request("PUT", "/depts", admin,
                deptBody(a1, a11, "A1", "子部门1", 1, 1, null, 0));
        assertThat(toChild.getInt("code")).isNotEqualTo(200);
        assertThat(toChild.getStr("message")).contains("自身或其下级");

        JSONObject moveRootUnderChild = request("PUT", "/depts", admin,
                deptBody(a, b, "A", "总部A", 1, 1, null, 0));
        assertThat(moveRootUnderChild.getInt("code")).isNotEqualTo(200);
        assertThat(moveRootUnderChild.getStr("message")).contains("根部门不能移动到其他部门下");

        JSONObject moveA1UnderB = request("PUT", "/depts", admin,
                deptBody(a1, b, "A1", "子部门1", 1, 1, null, 0));
        assertCode(moveA1UnderB, 200);
        assertThat(ancestorsOf(a1)).isEqualTo("0," + b + ",");
        assertThat(ancestorsOf(a11)).isEqualTo("0," + b + "," + a1 + ",");

        JSONObject disableA1 = request("PUT", "/depts", admin,
                deptBody(a1, b, "A1", "子部门1", 1, 0, null, 1));
        assertCode(disableA1, 200);

        JSONObject createUnderDisabled = request("POST", "/depts", admin,
                deptBody(null, a1, "A12", "禁用下新增", 1, 1, null));
        assertThat(createUnderDisabled.getInt("code")).isNotEqualTo(200);
        assertThat(createUnderDisabled.getStr("message")).contains("上级部门不存在或已禁用");

        JSONObject editDisabledKeepingParent = request("PUT", "/depts", admin,
                deptBody(a1, b, "A1", "禁用保留编辑", 3, 0, "仍禁用", 2));
        assertCode(editDisabledKeepingParent, 200);

        JSONObject editChildUnderDisabled = request("PUT", "/depts", admin,
                deptBody(a11, a1, "A11", "孙部门1", 1, 1, null, 0));
        assertCode(editChildUnderDisabled, 200);
        assertThat(ancestorsOf(a11)).isEqualTo("0," + b + "," + a1 + ",");

        // 新建根部门下的子部门；不能移到禁用部门下，可以移到根
        assertCode(request("POST", "/depts", admin, deptBody(null, b, "B1", "B子部门", 1, 1, null)), 200);
        long b1 = deptIdByCode("B1");
        JSONObject moveToDisabledParent = request("PUT", "/depts", admin,
                deptBody(b1, a1, "B1", "B子部门", 1, 1, null, 0));
        assertThat(moveToDisabledParent.getInt("code")).isNotEqualTo(200);
        assertThat(moveToDisabledParent.getStr("message")).contains("上级部门不存在或已禁用");
        JSONObject moveToRoot = request("PUT", "/depts", admin,
                deptBody(b1, 0L, "B1", "B子部门", 1, 1, null, 0));
        assertCode(moveToRoot, 200);
        assertThat(ancestorsOf(b1)).isEqualTo("0,");

        JSONObject moveToRootDisabled = request("PUT", "/depts", admin,
                deptBody(b1, 0L, "B1", "B子部门", 1, 0, null, 1));
        assertThat(moveToRootDisabled.getInt("code")).isNotEqualTo(200);
        assertThat(moveToRootDisabled.getStr("message")).contains("根部门不能禁用");
    }

    @Test
    void userDeptAssignmentFilterExportAndImport() throws Exception {
        assertCode(request("POST", "/depts", admin, deptBody(null, 0L, "HQ", "总部", 1, 1, null)), 200);
        long hq = deptIdByCode("HQ");
        assertCode(request("POST", "/depts", admin, deptBody(null, hq, "DEV", "研发部", 1, 1, null)), 200);
        long dev = deptIdByCode("DEV");
        Map<String, Object> teamBody = deptBody(null, dev, "TEAM", "平台组", 1, 1, null);
        teamBody.put("deptNameEn", "Platform Team");
        assertCode(request("POST", "/depts", admin, teamBody), 200);
        long team = deptIdByCode("TEAM");

        JSONObject user1 = request("POST", "/users", admin, userBody("deptuser1", "13800138101", team, null));
        assertCode(user1, 200);
        JSONObject user2 = request("POST", "/users", admin, userBody("deptuser2", "13800138102", dev, null));
        assertCode(user2, 200);
        JSONObject user3 = request("POST", "/users", admin, userBody("nodeptuser", "13800138103", null, null));
        assertCode(user3, 200);

        JSONObject page = request("GET", "/users/page?deptId=" + hq + "&size=50", admin, null);
        assertCode(page, 200);
        JSONArray records = page.getJSONObject("data").getJSONArray("records");
        assertThat(records).extracting(item -> ((JSONObject) item).getStr("username"))
                .containsExactlyInAnyOrder("deptuser1", "deptuser2");
        JSONObject first = records.stream().map(JSONObject.class::cast)
                .filter(item -> "deptuser1".equals(item.getStr("username"))).findFirst().orElseThrow();
        assertThat(first.getLong("deptId")).isEqualTo(team);
        assertThat(first.getStr("deptName")).isEqualTo("平台组");
        assertThat(first.getStr("deptNameEn")).isEqualTo("Platform Team");
        assertThat(first.getStr("deptCode")).isEqualTo("TEAM");

        JSONObject single = request("GET", "/users/" + first.getLong("id"), admin, null);
        assertCode(single, 200);
        assertThat(single.getJSONObject("data").getStr("deptName")).isEqualTo("平台组");
        assertThat(single.getJSONObject("data").getStr("deptNameEn")).isEqualTo("Platform Team");

        byte[] export = exportRequest("/users/export?deptId=" + dev, admin);
        List<ExcelSupport.SheetRow<UserExportRow>> exported =
                ExcelSupport.readSheetByIndex(export, UserExportRow.class, 0, 100);
        assertThat(exported).hasSize(2);
        UserExportRow teamRow = exported.stream().map(ExcelSupport.SheetRow::data)
                .filter(row -> "deptuser1".equals(row.getUsername())).findFirst().orElseThrow();
        assertThat(teamRow.getDeptCode()).isEqualTo("TEAM");
        assertThat(teamRow.getDeptName()).isEqualTo("平台组");

        UserImportRow importNew = new UserImportRow();
        importNew.setUsername("importeddept");
        importNew.setNickname("导入部门用户");
        importNew.setPhone("13800138104");
        importNew.setGender("未知");
        importNew.setEmail("");
        importNew.setDeptCode("team");
        importNew.setStatus("启用");
        importNew.setRemark("");
        importNew.setPassword("Passw0rd1");
        JSONObject imported = parseJson(postFile("/users/import", admin, "users.xlsx",
                ExcelSupport.write(List.of(importNew), UserImportRow.class, "用户")));
        assertCode(imported, 200);
        assertThat(imported.getJSONObject("data").getInt("successCount")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT dept_id FROM sys_user WHERE username = 'importeddept'", Long.class))
                .isEqualTo(team);

        UserImportRow unknownDept = importRow("unknown_dept_user", "13800138105", "NO_SUCH");
        UserImportRow wrongDept = importRow("wrong_dept_user", "13800138106", "");
        wrongDept.setDeptCode("NOT_EXIST");
        JSONObject failed = parseJson(postFile("/users/import", admin, "users.xlsx",
                ExcelSupport.write(List.of(unknownDept, wrongDept), UserImportRow.class, "用户")));
        assertCode(failed, 200);
        JSONObject failData = failed.getJSONObject("data");
        assertThat(failData.getInt("failureCount")).isEqualTo(2);
        assertThat(collectErrors(failData)).anyMatch(reason -> reason.contains("部门编码不存在：NOT_EXIST"));

        // 禁用部门：新分配拒绝，已有用户保留其禁用部门允许保存
        JSONObject disableTeam = request("PUT", "/depts", admin,
                deptBody(team, dev, "TEAM", "平台组", 1, 0, null, 0));
        assertCode(disableTeam, 200);
        JSONObject assignDisabled = request("POST", "/users", admin,
                userBody("disableddeptuser", "13800138107", team, null));
        assertThat(assignDisabled.getInt("code")).isNotEqualTo(200);
        assertThat(assignDisabled.getStr("message")).contains("部门已禁用，不能分配用户");

        long deptUserId = first.getLong("id");
        Map<String, Object> keepDisabled = userBody("deptuser1", "13800138101", team, deptUserId);
        JSONObject keepResp = request("PUT", "/users", admin, keepDisabled);
        assertCode(keepResp, 200);
        assertThat(jdbc.queryForObject("SELECT dept_id FROM sys_user WHERE id = ?", Long.class, deptUserId))
                .isEqualTo(team);

        Map<String, Object> clearDept = userBody("deptuser1", "13800138101", null, deptUserId);
        clearDept.put("version", jdbc.queryForObject("SELECT version FROM sys_user WHERE id = ?", Integer.class, deptUserId));
        assertCode(request("PUT", "/users", admin, clearDept), 200);
        assertThat(jdbc.queryForObject("SELECT dept_id FROM sys_user WHERE id = ?", Long.class, deptUserId)).isNull();
    }

    private List<String> collectErrors(JSONObject data) {
        JSONArray errors = data.getJSONArray("errors");
        java.util.List<String> list = new java.util.ArrayList<>();
        for (int i = 0; i < errors.size(); i++) {
            list.add(errors.getJSONObject(i).getStr("reason"));
        }
        return list;
    }

    private UserImportRow importRow(String username, String phone, String deptCode) {
        UserImportRow row = new UserImportRow();
        row.setUsername(username);
        row.setNickname(username);
        row.setPhone(phone);
        row.setGender("未知");
        row.setEmail("");
        row.setDeptCode(deptCode);
        row.setStatus("启用");
        row.setRemark("");
        row.setPassword("Passw0rd1");
        return row;
    }

    private Map<String, Object> userBody(String username, String phone, Long deptId, Long id) {
        Map<String, Object> body = new HashMap<>();
        if (id != null) {
            body.put("id", id);
            body.put("version", jdbc.queryForObject("SELECT version FROM sys_user WHERE id = ?", Integer.class, id));
        }
        body.put("username", username);
        body.put("nickname", username);
        body.put("phone", phone);
        body.put("gender", 0);
        body.put("status", 1);
        if (deptId != null) {
            body.put("deptId", deptId);
        }
        if (id == null) {
            body.put("password", "Secret123");
        }
        return body;
    }

    private Map<String, Object> deptBody(Long id, Long parentId, String code, String name,
                                         Integer sortOrder, Integer status, String remark) {
        return deptBody(id, parentId, code, name, sortOrder, status, remark, null);
    }

    private Map<String, Object> deptBody(Long id, Long parentId, String code, String name,
                                         Integer sortOrder, Integer status, String remark, Integer version) {
        Map<String, Object> body = new HashMap<>();
        if (id != null) body.put("id", id);
        if (version != null) body.put("version", version);
        body.put("parentId", parentId);
        body.put("deptCode", code);
        body.put("deptName", name);
        body.put("sortOrder", sortOrder);
        body.put("status", status);
        if (remark != null) body.put("remark", remark);
        return body;
    }

    private long deptIdByCode(String code) {
        return jdbc.queryForObject("SELECT id FROM sys_dept WHERE dept_code = ? AND deleted = 0", Long.class, code);
    }

    private String ancestorsOf(long id) {
        return jdbc.queryForObject("SELECT ancestors FROM sys_dept WHERE id = ?", String.class, id);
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
        assertThat(response.getInt("code")).as("response message: %s", response.getStr("message")).isEqualTo(code);
    }

    private byte[] exportRequest(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .GET();
        if (token != null) builder.header(StpUtil.getTokenName(), token);
        HttpResponse<byte[]> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private JSONObject parseJson(HttpResponse<byte[]> response) {
        return JSONUtil.parseObj(new String(response.body(), StandardCharsets.UTF_8));
    }

    private HttpResponse<byte[]> postFile(String path, String token, String filename, byte[] content) throws Exception {
        String boundary = "----DeptTestBoundary" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Type: " + ExcelSupport.XLSX_CONTENT_TYPE + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header(StpUtil.getTokenName(), token)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private void waitUntil(java.util.function.BooleanSupplier condition, String message) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(50);
        }
        assertThat(condition.getAsBoolean()).as("等待操作日志超时: %s", message).isTrue();
    }
}
