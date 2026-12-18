package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.fourdspace.admin.dto.system.dict.DictItemExcelRow;
import com.fourdspace.admin.dto.system.dict.DictTypeExcelRow;
import com.fourdspace.admin.dto.system.role.RoleExcelRow;
import com.fourdspace.admin.dto.system.user.UserExportRow;
import com.fourdspace.admin.dto.system.user.UserImportRow;
import com.fourdspace.admin.service.system.dict.SysDictService;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ExcelImportExportTest {
    private static final String XLSX_TYPE = ExcelSupport.XLSX_CONTENT_TYPE;

    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    SysDictService dictService;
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
        dictService.clearCache();
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void endpointsRequireLoginAndImportExportPermissions() throws Exception {
        assertThat(codeOf(exportRequest("/users/export", null))).isEqualTo(401);
        assertThat(codeOf(exportRequest("/users/export", reader))).isEqualTo(403);
        assertThat(codeOf(exportRequest("/roles/export", reader))).isEqualTo(403);
        assertThat(codeOf(exportRequest("/dicts/export", reader))).isEqualTo(403);
        assertThat(codeOf(postFile("/users/import", reader, "users.xlsx", userTemplateFilled()))).isEqualTo(403);
        assertThat(codeOf(postFile("/roles/import", reader, "roles.xlsx", roleTemplateFilled()))).isEqualTo(403);
        assertThat(codeOf(postFile("/dicts/import", reader, "dicts.xlsx", dictTemplateFilled()))).isEqualTo(403);
        assertThat(codeOf(exportRequest("/users/import-template", reader))).isEqualTo(403);

        HttpResponse<byte[]> export = exportRequest("/users/export", admin);
        assertThat(export.statusCode()).isEqualTo(200);
        assertThat(export.headers().firstValue("Content-Type").orElse("")).startsWith(XLSX_TYPE);
        assertThat(export.headers().firstValue("Content-Disposition").orElse(""))
                .contains("attachment", "users-", ".xlsx");
        assertThat(ExcelSupport.sheetNames(export.body())).containsExactly("用户");

        HttpResponse<byte[]> template = exportRequest("/users/import-template", admin);
        assertThat(template.statusCode()).isEqualTo(200);
        assertThat(template.body()).isNotEmpty();
        assertThat(ExcelSupport.sheetNames(template.body())).containsExactly("用户");
        assertThat(ExcelSupport.readSheetByIndex(template.body(), UserImportRow.class, 0, 10)).isEmpty();

        HttpResponse<byte[]> roleTemplate = exportRequest("/roles/import-template", admin);
        assertThat(ExcelSupport.sheetNames(roleTemplate.body())).containsExactly("角色");
        HttpResponse<byte[]> dictTemplate = exportRequest("/dicts/import-template", admin);
        assertThat(ExcelSupport.sheetNames(dictTemplate.body())).containsExactly("字典类型", "字典项");
    }

    @Test
    void userExportFiltersAllMatchesEscapesFormulasAndOmitsPassword() throws Exception {
        jdbc.update("UPDATE sys_user SET gender = 1, email = 'reader@example.com', status = 0 WHERE id = 2");
        jdbc.update("INSERT INTO sys_user (id, username, nickname, phone, gender, email, remark, password, status) "
                + "VALUES (50, 'formula', '=SUM(A1:A2)', '13800138050', 2, '@cmd', '+1+1', 'pw', 1)");

        List<ExcelSupport.SheetRow<UserExportRow>> rows = ExcelSupport.readSheetByIndex(
                exportRequest("/users/export", admin).body(), UserExportRow.class, 0, 100);
        assertThat(rows).hasSize(5);
        UserExportRow formula = rows.stream().map(ExcelSupport.SheetRow::data)
                .filter(row -> "formula".equals(row.getUsername())).findFirst().orElseThrow();
        assertThat(formula.getNickname()).isEqualTo("'=SUM(A1:A2)");
        assertThat(formula.getEmail()).isEqualTo("'@cmd");
        assertThat(formula.getRemark()).isEqualTo("'+1+1");
        assertThat(formula.getGender()).isEqualTo("女");
        assertThat(formula.getStatus()).isEqualTo("启用");
        UserExportRow readerRow = rows.stream().map(ExcelSupport.SheetRow::data)
                .filter(row -> "reader".equals(row.getUsername())).findFirst().orElseThrow();
        assertThat(readerRow.getGender()).isEqualTo("男");
        assertThat(readerRow.getEmail()).isEqualTo("reader@example.com");
        assertThat(readerRow.getStatus()).isEqualTo("禁用");
        assertNoPasswordHeader(exportRequest("/users/export", admin).body());

        List<ExcelSupport.SheetRow<UserExportRow>> filtered = ExcelSupport.readSheetByIndex(
                exportRequest("/users/export?username=read&status=1", admin).body(), UserExportRow.class, 0, 100);
        assertThat(filtered).isEmpty();
        List<ExcelSupport.SheetRow<UserExportRow>> onlyReader = ExcelSupport.readSheetByIndex(
                exportRequest("/users/export?username=read&status=0", admin).body(), UserExportRow.class, 0, 100);
        assertThat(onlyReader).hasSize(1);
        assertThat(onlyReader.get(0).data().getUsername()).isEqualTo("reader");
        assertThat(jsonRequest("GET", "/users/export?status=9", admin, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void userImportCreatesHashedUserAndUpdatesExistingWithoutTouchingPassword() throws Exception {
        UserImportRow created = new UserImportRow();
        created.setUsername("imported1");
        created.setNickname("导入用户");
        created.setPhone("13800138001");
        created.setGender("男");
        created.setEmail("imported1@example.com");
        created.setStatus("启用");
        created.setRemark("=SUM(A1)");
        created.setPassword("Passw0rd1");

        UserImportRow update = new UserImportRow();
        update.setUsername("reader");
        update.setNickname("只读用户改");
        update.setPhone("13800138002");
        update.setGender("女");
        update.setEmail("reader@example.com");
        update.setStatus("禁用");
        update.setRemark("更新备注");

        byte[] workbook = ExcelSupport.write(List.of(created, update), UserImportRow.class, "用户");
        JSONObject response = parseJson(postFile("/users/import", admin, "users.xlsx", workbook));
        assertCode(response, 200);
        JSONObject result = response.getJSONObject("data");
        assertThat(result.getInt("total")).isEqualTo(2);
        assertThat(result.getInt("successCount")).isEqualTo(2);
        assertThat(result.getInt("failureCount")).isZero();
        assertThat(result.getJSONArray("errors")).isEmpty();

        Map<String, Object> inserted = jdbc.queryForMap("SELECT * FROM sys_user WHERE username = 'imported1'");
        assertThat((String) inserted.get("password")).startsWith("$2");
        assertThat(inserted.get("password")).isNotEqualTo("Passw0rd1");
        assertThat(BCrypt.checkpw("Passw0rd1", (String) inserted.get("password"))).isTrue();
        assertThat(inserted.get("nickname")).isEqualTo("导入用户");
        assertThat(inserted.get("phone")).isEqualTo("13800138001");
        assertThat(((Number) inserted.get("gender")).intValue()).isEqualTo(1);
        assertThat(((Number) inserted.get("status")).intValue()).isEqualTo(1);

        Map<String, Object> updated = jdbc.queryForMap("SELECT * FROM sys_user WHERE id = 2");
        assertThat(updated.get("nickname")).isEqualTo("只读用户改");
        assertThat(updated.get("phone")).isEqualTo("13800138002");
        assertThat(((Number) updated.get("gender")).intValue()).isEqualTo(2);
        assertThat(updated.get("email")).isEqualTo("reader@example.com");
        assertThat(updated.get("remark")).isEqualTo("更新备注");
        assertThat(((Number) updated.get("status")).intValue()).isZero();
        assertThat(updated.get("password")).isEqualTo("reader-pass");

        awaitOperLog("module = '用户管理' AND action = '导入用户'", 1);
        assertThat(jdbc.queryForObject(
                "SELECT oper_type FROM sys_oper_log WHERE action = '导入用户' ORDER BY id DESC LIMIT 1", Integer.class))
                .isEqualTo(7);
    }

    @Test
    void userImportReportsRowErrorsAndWritesNothingWhenAnyRowFails() throws Exception {
        UserImportRow good = userRow("goodnew", "13800138011", "Passw0rd1");
        UserImportRow adminRow = userRow("admin", "13800138012", "Passw0rd1");
        UserImportRow dupName = userRow("goodnew", "13800138013", "Passw0rd1");
        UserImportRow weak = userRow("weakuser", "13800138014", "123");
        UserImportRow dupPhone = userRow("phoneclash", "13800138011", "Passw0rd1");
        UserImportRow badGender = userRow("badgender", "13800138015", "Passw0rd1");
        badGender.setGender("其他");
        UserImportRow badStatus = userRow("badstatus", "13800138016", "Passw0rd1");
        badStatus.setStatus("暂停");
        UserImportRow missingPassword = userRow("nopwd", "13800138017", null);

        byte[] workbook = ExcelSupport.write(
                List.of(good, adminRow, dupName, weak, dupPhone, badGender, badStatus, missingPassword),
                UserImportRow.class, "用户");
        JSONObject response = parseJson(postFile("/users/import", admin, "users.xlsx", workbook));
        assertCode(response, 200);
        JSONObject result = response.getJSONObject("data");
        assertThat(result.getInt("total")).isEqualTo(8);
        assertThat(result.getInt("successCount")).isZero();
        assertThat(result.getInt("failureCount")).isEqualTo(8);
        Map<Integer, String> errors = errorsByRow(result);
        assertThat(errors.get(3)).contains("内置管理员不允许通过导入修改");
        assertThat(errors.get(4)).contains("用户名在文件中重复");
        assertThat(errors.get(5)).contains("初始密码长度不能少于", "初始密码需同时包含字母和数字");
        assertThat(errors.get(6)).contains("手机号在文件中重复");
        assertThat(errors.get(7)).contains("性别取值不正确");
        assertThat(errors.get(8)).contains("状态取值不正确");
        assertThat(errors.get(9)).contains("新增用户必须填写初始密码");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username IN ('goodnew','weakuser','phoneclash','badgender','badstatus','nopwd')",
                Long.class)).isZero();

        jdbc.update("UPDATE sys_user SET phone = '13900139000' WHERE id = 3");
        UserImportRow phoneTaken = userRow("phoneowner", "13900139000", "Passw0rd1");
        JSONObject conflict = parseJson(postFile("/users/import", admin, "users.xlsx",
                ExcelSupport.write(List.of(phoneTaken), UserImportRow.class, "用户")));
        assertCode(conflict, 200);
        assertThat(errorsByRow(conflict.getJSONObject("data")).get(2)).contains("手机号已存在");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = 'phoneowner'", Long.class)).isZero();
    }

    @Test
    void userImportValidatesFileTypeSizeMagicAndRowLimit() throws Exception {
        assertThat(importMessage("users.txt", new byte[]{1, 2, 3})).contains("仅支持导入 .xlsx 格式的文件");
        assertThat(importMessage("users.xlsx", new byte[0])).contains("请选择要导入的 Excel 文件");
        assertThat(importMessage("users.xlsx", "not a zip".getBytes(StandardCharsets.UTF_8)))
                .contains("文件格式不正确");
        assertThat(importMessage("users.xlsx", new byte[5 * 1024 * 1024 + 16])).contains("导入文件不能超过 5MB");

        byte[] emptyTemplate = ExcelSupport.write(List.of(), UserImportRow.class, "用户");
        assertThat(importMessage("users.xlsx", emptyTemplate)).contains("导入文件没有可导入的数据");

        List<UserImportRow> tooMany = new ArrayList<>();
        for (int i = 0; i < ExcelSupport.MAX_IMPORT_ROWS + 1; i++) {
            tooMany.add(userRow("bulk" + i, null, "Passw0rd1"));
        }
        byte[] bulk = ExcelSupport.write(tooMany, UserImportRow.class, "用户");
        assertThat(importMessage("users.xlsx", bulk)).contains("单次导入不能超过 2000 行");
    }

    @Test
    void roleExportImportUpdatesAndProtectsAdminAndExistingMenus() throws Exception {
        byte[] exported = exportRequest("/roles/export", admin).body();
        assertThat(ExcelSupport.sheetNames(exported)).containsExactly("角色");
        List<ExcelSupport.SheetRow<RoleExcelRow>> rows = ExcelSupport.readSheetByIndex(
                exported, RoleExcelRow.class, 0, 100);
        assertThat(rows).hasSize(4);
        assertThat(rows.stream().map(ExcelSupport.SheetRow::data).map(RoleExcelRow::getRoleCode))
                .containsExactly("admin", "reader", "operator", "disabled_role");
        List<ExcelSupport.SheetRow<RoleExcelRow>> filtered = ExcelSupport.readSheetByIndex(
                exportRequest("/roles/export?roleCode=read&status=1", admin).body(), RoleExcelRow.class, 0, 100);
        assertThat(filtered).hasSize(1);
        assertThat(filtered.get(0).data().getRoleName()).isEqualTo("只读角色");

        List<Long> menusBefore = jdbc.queryForList(
                "SELECT menu_id FROM sys_role_menu WHERE role_id = 2 ORDER BY menu_id", Long.class);

        RoleExcelRow updateReader = new RoleExcelRow("更新只读角色", "Reader2", "reader", "禁用", "15", "更新说明");
        RoleExcelRow created = new RoleExcelRow("审计员", "Auditor", "auditor", "启用", "40", "新岗位");
        JSONObject response = parseJson(postFile("/roles/import", admin, "roles.xlsx",
                ExcelSupport.write(List.of(updateReader, created), RoleExcelRow.class, "角色")));
        assertCode(response, 200);
        assertThat(response.getJSONObject("data").getInt("successCount")).isEqualTo(2);

        Map<String, Object> readerRole = jdbc.queryForMap("SELECT * FROM sys_role WHERE id = 2");
        assertThat(readerRole.get("role_name")).isEqualTo("更新只读角色");
        assertThat(readerRole.get("role_name_en")).isEqualTo("Reader2");
        assertThat(((Number) readerRole.get("status")).intValue()).isZero();
        assertThat(((Number) readerRole.get("sort_order")).intValue()).isEqualTo(15);
        assertThat(readerRole.get("remark")).isEqualTo("更新说明");
        assertThat(jdbc.queryForList("SELECT menu_id FROM sys_role_menu WHERE role_id = 2 ORDER BY menu_id", Long.class))
                .isEqualTo(menusBefore);

        Map<String, Object> auditor = jdbc.queryForMap("SELECT * FROM sys_role WHERE role_code = 'auditor'");
        assertThat(auditor.get("role_name")).isEqualTo("审计员");
        assertThat(((Number) auditor.get("sort_order")).intValue()).isEqualTo(40);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ?", Long.class, auditor.get("id"))).isZero();

        RoleExcelRow adminRow = new RoleExcelRow("篡改管理员", "Admin", "admin", "启用", "0", "x");
        RoleExcelRow dup1 = new RoleExcelRow("角色一", "One", "new_role", "启用", "1", "");
        RoleExcelRow dup2 = new RoleExcelRow("角色二", "Two", "new_role", "启用", "2", "");
        RoleExcelRow badCode = new RoleExcelRow("坏编码", "Bad", "Bad Code", "启用", "3", "");
        RoleExcelRow badSort = new RoleExcelRow("坏排序", "BadSort", "bad_sort", "启用", "abc", "");
        JSONObject failed = parseJson(postFile("/roles/import", admin, "roles.xlsx",
                ExcelSupport.write(List.of(adminRow, dup1, dup2, badCode, badSort), RoleExcelRow.class, "角色")));
        assertCode(failed, 200);
        assertThat(failed.getJSONObject("data").getInt("successCount")).isZero();
        assertThat(failed.getJSONObject("data").getInt("failureCount")).isEqualTo(5);
        Map<Integer, String> errors = errorsByRow(failed.getJSONObject("data"));
        assertThat(errors.get(2)).contains("admin 为内置角色，不允许通过导入修改");
        assertThat(errors.get(4)).contains("角色编码在文件中重复");
        assertThat(errors.get(5)).contains("角色编码须以小写字母开头");
        assertThat(errors.get(6)).contains("排序必须为 0 到 9999 之间的整数");
        assertThat(jdbc.queryForObject("SELECT role_name FROM sys_role WHERE id = 1", String.class))
                .isEqualTo("超级管理员");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role WHERE role_code = 'new_role'", Long.class)).isZero();
    }

    @Test
    void dictExportTemplateAndImportManageTypesAndItemsWithoutDeletingOthers() throws Exception {
        jdbc.update("INSERT INTO sys_dict_type (id, dict_code, dict_name, dict_name_en, status, sort_order, remark) "
                + "VALUES (100, 'untouched', '未涉及字典', 'Untouched', 1, 0, '')");
        jdbc.update("INSERT INTO sys_dict_item (id, dict_id, item_value, item_label, item_label_en, tag_type, status, sort_order) "
                + "VALUES (100, 100, 'x', 'X值', 'X', 'default', 1, 1)");

        byte[] exported = exportRequest("/dicts/export", admin).body();
        assertThat(ExcelSupport.sheetNames(exported)).containsExactly("字典类型", "字典项");
        assertThat(ExcelSupport.readSheetByName(exported, DictTypeExcelRow.class, "字典类型", 100)).hasSize(2);
        assertThat(ExcelSupport.readSheetByName(exported, DictItemExcelRow.class, "字典项", 100)).hasSize(3);
        List<ExcelSupport.SheetRow<DictTypeExcelRow>> filteredTypes = ExcelSupport.readSheetByName(
                exportRequest("/dicts/export?dictCode=common", admin).body(), DictTypeExcelRow.class, "字典类型", 100);
        assertThat(filteredTypes).hasSize(1);
        assertThat(filteredTypes.get(0).data().getDictCode()).isEqualTo("common_status");

        // 预热 options 缓存，验证导入后提交即失效
        assertThat(jsonRequest("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status")).hasSize(2);

        List<DictTypeExcelRow> types = List.of(
                new DictTypeExcelRow("common_status", "通用状态（更新）", "Common status", "启用", "3", "更新"),
                new DictTypeExcelRow("new_type", "新字典", "New type", "启用", "5", "新"));
        List<DictItemExcelRow> items = List.of(
                new DictItemExcelRow("common_status", "1", "开启", "On", "info", "启用", "1"),
                new DictItemExcelRow("common_status", "0", "关闭", "Off", "default", "禁用", "2"),
                new DictItemExcelRow("common_status", "extra", "额外", "Extra", "", "启用", "3"),
                new DictItemExcelRow("new_type", "A", "选项A", "Option A", "success", "启用", "1"));
        JSONObject response = parseJson(postFile("/dicts/import", admin, "dicts.xlsx", dictWorkbook(types, items)));
        assertCode(response, 200);
        JSONObject result = response.getJSONObject("data");
        assertThat(result.getInt("total")).isEqualTo(6);
        assertThat(result.getInt("successCount")).isEqualTo(6);
        assertThat(result.getInt("failureCount")).isZero();

        assertThat(jdbc.queryForObject("SELECT dict_name FROM sys_dict_type WHERE id = 1", String.class))
                .isEqualTo("通用状态（更新）");
        assertThat(jdbc.queryForObject("SELECT dict_name FROM sys_dict_type WHERE dict_code = 'new_type'", String.class))
                .isEqualTo("新字典");
        Map<String, Object> item1 = jdbc.queryForMap("SELECT * FROM sys_dict_item WHERE dict_id = 1 AND item_value = '1'");
        assertThat(item1.get("item_label")).isEqualTo("开启");
        assertThat(item1.get("item_label_en")).isEqualTo("On");
        assertThat(item1.get("tag_type")).isEqualTo("info");
        Map<String, Object> item0 = jdbc.queryForMap("SELECT * FROM sys_dict_item WHERE dict_id = 1 AND item_value = '0'");
        assertThat(item0.get("item_label")).isEqualTo("关闭");
        assertThat(((Number) item0.get("status")).intValue()).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dict_item WHERE dict_id = 1 AND item_value = 'extra'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dict_item i JOIN sys_dict_type t ON i.dict_id = t.id "
                        + "WHERE t.dict_code = 'new_type' AND i.item_value = 'A'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT dict_name FROM sys_dict_type WHERE id = 100", String.class))
                .isEqualTo("未涉及字典");
        assertThat(jdbc.queryForObject("SELECT item_label FROM sys_dict_item WHERE id = 100", String.class))
                .isEqualTo("X值");

        JSONArray options = jsonRequest("GET", "/dicts/options?codes=common_status,new_type", reader, null)
                .getJSONObject("data").getJSONArray("common_status");
        assertThat(options).hasSize(2);
        assertThat(options.getJSONObject(0).getStr("value")).isEqualTo("1");
        assertThat(options.getJSONObject(0).getStr("label")).isEqualTo("开启");
        assertThat(options.getJSONObject(1).getStr("value")).isEqualTo("extra");

        // 缺工作表
        byte[] singleSheet = ExcelSupport.write(List.of(types.get(0)), DictTypeExcelRow.class, "字典类型");
        JSONObject missing = parseJson(postFile("/dicts/import", admin, "dicts.xlsx", singleSheet));
        assertThat(missing.getInt("code")).isNotEqualTo(200);
        assertThat(missing.getStr("message")).contains("缺少工作表");

        // 校验失败整批不写入
        List<DictTypeExcelRow> badTypes = List.of(
                new DictTypeExcelRow("should_not_exist", "不应写入", "Nope", "启用", "1", ""),
                new DictTypeExcelRow("should_not_exist", "重复编码", "Dup", "启用", "2", ""),
                new DictTypeExcelRow("Bad-Code", "非法编码", "Bad", "启用", "3", ""));
        List<DictItemExcelRow> badItems = List.of(
                new DictItemExcelRow("missing_code", "a", "缺失类型", "", "", "启用", "1"),
                new DictItemExcelRow("common_status", "extra", "重复项键", "", "", "启用", "1"),
                new DictItemExcelRow("common_status", "extra", "重复项键2", "", "", "启用", "2"),
                new DictItemExcelRow("common_status", "bad", "坏标签", "", "danger", "启用", "3"),
                new DictItemExcelRow("common_status", "bad", "坏值", "", "default", "启用", "abc"));
        JSONObject failed = parseJson(postFile("/dicts/import", admin, "dicts.xlsx", dictWorkbook(badTypes, badItems)));
        assertCode(failed, 200);
        assertThat(failed.getJSONObject("data").getInt("successCount")).isZero();
        assertThat(failed.getJSONObject("data").getInt("total")).isEqualTo(8);
        JSONObject failedData = failed.getJSONObject("data");
        assertRowError(failedData, 3, "[字典类型]", "字典编码在文件中重复");
        assertRowError(failedData, 4, "[字典类型]", "字典编码须以小写字母开头");
        assertRowError(failedData, 2, "[字典项]", "字典编码不存在");
        assertRowError(failedData, 4, "[字典项]", "字典项在文件中重复");
        assertRowError(failedData, 5, "[字典项]", "标签样式不正确");
        assertRowError(failedData, 6, "[字典项]", "排序必须为 0 到 9999 之间的整数");
        Map<String, Object> unchangedExtra = jdbc.queryForMap(
                "SELECT * FROM sys_dict_item WHERE dict_id = 1 AND item_value = 'extra'");
        assertThat(unchangedExtra.get("item_label")).isEqualTo("额外");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dict_type WHERE dict_code IN ('should_not_exist','Bad-Code')", Long.class)).isZero();
    }

    @Test
    void exportAndTemplateActionsAreAudited() throws Exception {
        exportRequest("/users/export", admin);
        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '用户管理' AND action = '导出用户'", Long.class) == 1);
        Map<String, Object> exportLog = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE action = '导出用户' ORDER BY id DESC LIMIT 1");
        assertThat(exportLog.get("oper_type")).isEqualTo(5);
        assertThat(exportLog.get("status")).isEqualTo(1);
        assertThat((String) exportLog.get("request_url")).endsWith("/users/export");

        exportRequest("/dicts/import-template", admin);
        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '数据字典' AND action = '下载字典导入模板'", Long.class) == 1);
        assertThat(jdbc.queryForObject(
                "SELECT oper_type FROM sys_oper_log WHERE action = '下载字典导入模板' ORDER BY id DESC LIMIT 1",
                Integer.class)).isEqualTo(5);

        postFile("/users/import", admin, "users.xlsx", userTemplateFilled());
        waitUntil(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_oper_log WHERE module = '用户管理' AND action = '导入用户'", Long.class) == 1);
        Map<String, Object> importLog = jdbc.queryForMap(
                "SELECT * FROM sys_oper_log WHERE action = '导入用户' ORDER BY id DESC LIMIT 1");
        assertThat(importLog.get("oper_type")).isEqualTo(7);
        assertThat(importLog.get("status")).isEqualTo(1);
        assertThat((String) importLog.get("request_url")).endsWith("/users/import");
        assertThat(String.valueOf(importLog.get("request_params"))).doesNotContain("Passw0rd");
    }

    private UserImportRow userRow(String username, String phone, String password) {
        UserImportRow row = new UserImportRow();
        row.setUsername(username);
        row.setNickname("用户" + username);
        row.setPhone(phone);
        row.setGender("未知");
        row.setEmail("");
        row.setStatus("启用");
        row.setRemark("");
        row.setPassword(password);
        return row;
    }

    private byte[] userTemplateFilled() {
        return ExcelSupport.write(List.of(userRow("audit_new", "13800138090", "Passw0rd1")),
                UserImportRow.class, "用户");
    }

    private byte[] roleTemplateFilled() {
        return ExcelSupport.write(List.of(new RoleExcelRow("审计员", "Auditor", "auditor_x", "启用", "10", "")),
                RoleExcelRow.class, "角色");
    }

    private byte[] dictTemplateFilled() {
        return dictWorkbook(
                List.of(new DictTypeExcelRow("audit_type", "审计字典", "Audit", "启用", "1", "")),
                List.of(new DictItemExcelRow("audit_type", "a", "选项A", "A", "default", "启用", "1")));
    }

    private byte[] dictWorkbook(List<DictTypeExcelRow> types, List<DictItemExcelRow> items) {
        return ExcelSupport.writeSheets(List.of(
                new ExcelSupport.SheetData("字典类型", DictTypeExcelRow.class, types),
                new ExcelSupport.SheetData("字典项", DictItemExcelRow.class, items)));
    }

    private Map<Integer, String> errorsByRow(JSONObject data) {
        Map<Integer, String> errors = new HashMap<>();
        JSONArray array = data.getJSONArray("errors");
        for (int i = 0; i < array.size(); i++) {
            JSONObject error = array.getJSONObject(i);
            errors.put(error.getInt("rowNumber"), error.getStr("reason"));
        }
        return errors;
    }

    private void assertRowError(JSONObject data, int rowNumber, String prefix, String expectedPart) {
        JSONArray array = data.getJSONArray("errors");
        List<String> matched = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject error = array.getJSONObject(i);
            if (error.getInt("rowNumber") == rowNumber && error.getStr("reason").startsWith(prefix)) {
                matched.add(error.getStr("reason"));
            }
        }
        assertThat(matched).as("errors at row %d with prefix %s", rowNumber, prefix)
                .anySatisfy(reason -> assertThat(reason).contains(expectedPart));
    }

    private void assertNoPasswordHeader(byte[] workbook) {
        List<Map<Integer, String>> raw = new ArrayList<>();
        cn.idev.excel.FastExcel.read(new java.io.ByteArrayInputStream(workbook),
                new cn.idev.excel.read.listener.ReadListener<Map<Integer, String>>() {
                    @Override
                    public void invoke(Map<Integer, String> data, cn.idev.excel.context.AnalysisContext context) {
                        raw.add(data);
                    }

                    @Override
                    public void doAfterAllAnalysed(cn.idev.excel.context.AnalysisContext context) {
                    }
                }).headRowNumber(0).sheet(0).doRead();
        assertThat(raw).isNotEmpty();
        assertThat(raw.get(0).values()).containsExactly(
                        "用户名", "昵称", "手机号", "性别", "邮箱", "部门编码", "部门名称", "状态", "备注")
                .noneMatch(header -> header.contains("密码"));
    }

    private String importMessage(String filename, byte[] content) throws Exception {
        String[] captured = new String[1];
        HttpResponse<byte[]> response = postFile("/users/import", admin, filename, content);
        JSONObject json = JSONUtil.parseObj(new String(response.body(), StandardCharsets.UTF_8));
        captured[0] = json.getStr("message");
        return captured[0];
    }

    private HttpResponse<byte[]> postFile(String path, String token, String filename, byte[] content) throws Exception {
        String boundary = "----ExcelImportExportTestBoundary" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Type: " + XLSX_TYPE + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<byte[]> exportRequest(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + path)).GET();
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private JSONObject jsonRequest(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)));
        String response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString()).body();
        return JSONUtil.parseObj(response);
    }

    private JSONObject parseJson(HttpResponse<byte[]> response) {
        return JSONUtil.parseObj(new String(response.body(), StandardCharsets.UTF_8));
    }

    private int codeOf(HttpResponse<byte[]> response) {
        String type = response.headers().firstValue("Content-Type").orElse("");
        if (type.startsWith(XLSX_TYPE)) {
            return 200;
        }
        return parseJson(response).getInt("code");
    }

    private String base() {
        return "http://127.0.0.1:" + port + "/api";
    }

    private void assertCode(JSONObject response, int code) {
        assertThat(response.getInt("code")).as("response: %s", response).isEqualTo(code);
    }

    private void awaitOperLog(String where, long expected) throws Exception {
        waitUntil(() -> jdbc.queryForObject("SELECT COUNT(*) FROM sys_oper_log WHERE " + where, Long.class) >= expected);
    }

    private void waitUntil(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(condition.getAsBoolean()).as("condition not met within timeout").isTrue();
    }
}
