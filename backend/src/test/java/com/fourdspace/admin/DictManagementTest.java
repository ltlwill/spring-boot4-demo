package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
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
class DictManagementTest {
    @LocalServerPort
    int port;
    @Autowired
    DataSource dataSource;
    @Autowired
    SysDictService dictService;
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
        dictService.clearCache();
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
        unassigned = StpUtil.getStpLogic().createLoginSession(3L);
        operator = StpUtil.getStpLogic().createLoginSession(4L);
    }

    @Test
    void managementEndpointsRequireLoginAndPermissionsWhileOptionsOnlyRequireLogin() throws Exception {
        assertCode(request("GET", "/dicts/page", null, null), 401);
        assertCode(request("GET", "/dicts/page", reader, null), 403);
        assertCode(request("POST", "/dicts", reader, type("gender", "性别")), 403);
        assertCode(request("DELETE", "/dicts/1", reader, null), 403);
        assertCode(request("POST", "/dicts/1/items", operator, item("other", "其他")), 403);
        assertCode(request("GET", "/dicts/options?codes=common_status", null, null), 401);
        assertCode(request("GET", "/dicts/options?codes=common_status", unassigned, null), 200);
        assertCode(request("GET", "/dicts/options?codes=common_status", reader, null), 200);
    }

    @Test
    void typeCrudSupportsFiltersValidationAndCodeReuse() throws Exception {
        assertCode(request("POST", "/dicts", admin, type("gender", "性别")), 200);
        JSONObject page = request("GET", "/dicts/page?current=1&size=10&dictCode=gend&status=1", admin, null)
                .getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        JSONObject created = page.getJSONArray("records").getJSONObject(0);
        long id = created.getLong("id");
        assertThat(created.getStr("dictName")).isEqualTo("性别");
        assertThat(created.getStr("dictNameEn")).isEqualTo("Gender");

        assertThat(request("POST", "/dicts", admin, type("gender", "重复编码")).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/dicts", admin, type("Bad Code", "非法编码")).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/dicts/page?size=0", admin, null).getInt("code")).isNotEqualTo(200);

        Map<String, Object> update = type("gender", "性别（改）");
        update.put("id", id);
        update.put("status", 0);
        update.put("sortOrder", 5);
        assertCode(request("PUT", "/dicts", admin, update), 200);
        assertThat(request("GET", "/dicts/page?dictCode=gend&status=1", admin, null)
                .getJSONObject("data").getLong("total")).isZero();

        Map<String, Object> renamedCode = type("gender2", "改名编码");
        renamedCode.put("id", id);
        assertThat(request("PUT", "/dicts", admin, renamedCode).getInt("code")).isNotEqualTo(200);

        assertCode(request("DELETE", "/dicts/" + id, admin, null), 200);
        assertThat(request("GET", "/dicts/page?dictCode=gend", admin, null)
                .getJSONObject("data").getLong("total")).isZero();
        assertThat(request("DELETE", "/dicts/" + id, admin, null).getInt("code")).isNotEqualTo(200);

        assertCode(request("POST", "/dicts", admin, type("gender", "复用编码")), 200);
        assertThat(request("GET", "/dicts/page?dictCode=gend", admin, null)
                .getJSONObject("data").getLong("total")).isEqualTo(1);
    }

    @Test
    void optionsReturnEnabledItemsWithLabelsAndInvalidateAfterWrites() throws Exception {
        JSONObject first = request("GET", "/dicts/options?codes=common_status", reader, null).getJSONObject("data");
        JSONArray items = first.getJSONArray("common_status");
        assertThat(items.size()).isEqualTo(2);
        assertThat(items.getJSONObject(0).getStr("value")).isEqualTo("1");
        assertThat(items.getJSONObject(0).getStr("label")).isEqualTo("启用");
        assertThat(items.getJSONObject(0).getStr("labelEn")).isEqualTo("Enabled");
        assertThat(items.getJSONObject(0).getStr("tagType")).isEqualTo("success");
        assertThat(items.getJSONObject(1).getStr("label")).isEqualTo("禁用");

        assertCode(request("POST", "/dicts/1/items", admin,
                item("unknown", "未知")), 200);
        JSONArray refreshed = request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status");
        assertThat(refreshed.size()).isEqualTo(3);
        assertThat(refreshed.getJSONObject(2).getStr("value")).isEqualTo("unknown");

        assertThat(request("GET", "/dicts/options?codes=common_status,missing_code", reader, null)
                .getJSONObject("data").getJSONArray("missing_code")).isEmpty();
        assertThat(request("GET", "/dicts/options?codes=Bad-Code", reader, null).getInt("code"))
                .isNotEqualTo(200);
        assertThat(request("GET", "/dicts/options", reader, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void itemCrudValidatesValuesAndReflectsStatusChanges() throws Exception {
        assertCode(request("POST", "/dicts/1/items", admin, item("other", "其他")), 200);
        List<JSONObject> items = request("GET", "/dicts/1/items", admin, null)
                .getJSONArray("data").toList(JSONObject.class);
        assertThat(items).hasSize(3);
        long itemId = items.stream().filter(row -> "other".equals(row.getStr("itemValue")))
                .findFirst().orElseThrow().getLong("id");

        assertThat(request("POST", "/dicts/1/items", admin, item("other", "重复值")).getInt("code"))
                .isNotEqualTo(200);
        Map<String, Object> badTag = item("tagged", "标签");
        badTag.put("tagType", "danger");
        assertThat(request("POST", "/dicts/1/items", admin, badTag).getInt("code")).isNotEqualTo(200);
        Map<String, Object> badValue = item("bad value", "非法值");
        assertThat(request("POST", "/dicts/1/items", admin, badValue).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/dicts/99999/items", admin, item("ghost", "幽灵")).getInt("code"))
                .isNotEqualTo(200);

        Map<String, Object> update = item("other", "其他（改）");
        update.put("id", itemId);
        update.put("status", 0);
        update.put("tagType", "warning");
        assertCode(request("PUT", "/dicts/1/items", admin, update), 200);
        assertThat(request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status").toList(JSONObject.class))
                .noneMatch(row -> "other".equals(row.getStr("value")));

        assertThat(request("PUT", "/dicts/99999/items", admin, update).getInt("code")).isNotEqualTo(200);
        assertCode(request("DELETE", "/dicts/1/items/" + itemId, admin, null), 200);
        assertThat(request("GET", "/dicts/1/items", admin, null).getJSONArray("data").size()).isEqualTo(2);
        assertCode(request("POST", "/dicts/1/items", admin, item("other", "复用的值")), 200);
    }

    @Test
    void disabledTypesAndItemsAreHiddenFromOptionsAndUtility() throws Exception {
        assertThat(dictService.label("common_status", "1")).isEqualTo("启用");
        assertThat(dictService.labelMap("common_status")).containsEntry("0", "禁用");
        assertThat(dictService.contains("common_status", "1")).isTrue();
        assertThat(dictService.contains("common_status", "9")).isFalse();
        assertThat(dictService.label("missing_code", "1")).isNull();
        assertThat(dictService.labelMap("missing_code")).isEmpty();

        Map<String, Object> disableType = type("common_status", "通用状态");
        disableType.put("id", 1);
        disableType.put("status", 0);
        assertCode(request("PUT", "/dicts", admin, disableType), 200);
        assertThat(request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status")).isEmpty();
        assertThat(dictService.label("common_status", "1")).isNull();

        disableType.put("status", 1);
        assertCode(request("PUT", "/dicts", admin, disableType), 200);
        assertThat(request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status").size()).isEqualTo(2);

        Map<String, Object> disableItem = item("1", "启用");
        disableItem.put("id", 1);
        disableItem.put("status", 0);
        assertCode(request("PUT", "/dicts/1/items", admin, disableItem), 200);
        assertThat(request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status").toList(JSONObject.class))
                .noneMatch(row -> "1".equals(row.getStr("value")));
        assertThat(dictService.label("common_status", "1")).isNull();
    }

    @Test
    void deletingTypeRemovesItsItemsAndRecreatedCodeStartsEmpty() throws Exception {
        Map<String, Object> gender = type("gender", "性别");
        assertCode(request("POST", "/dicts", admin, gender), 200);
        long typeId = jdbc.queryForObject(
                "SELECT id FROM sys_dict_type WHERE dict_code = 'gender' AND deleted = 0", Long.class);
        assertCode(request("POST", "/dicts/" + typeId + "/items", admin, item("M", "男")), 200);
        assertThat(request("GET", "/dicts/options?codes=gender", reader, null)
                .getJSONObject("data").getJSONArray("gender").size()).isEqualTo(1);

        assertCode(request("DELETE", "/dicts/" + typeId, admin, null), 200);
        assertThat(request("GET", "/dicts/options?codes=gender", reader, null)
                .getJSONObject("data").getJSONArray("gender")).isEmpty();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dict_item WHERE dict_id = ? AND deleted = 0", Long.class, typeId)).isZero();
        assertThat(request("GET", "/dicts/" + typeId + "/items", admin, null).getInt("code")).isNotEqualTo(200);

        assertCode(request("POST", "/dicts", admin, type("gender", "新的性别")), 200);
        assertThat(request("GET", "/dicts/options?codes=gender", reader, null)
                .getJSONObject("data").getJSONArray("gender")).isEmpty();
    }

    @Test
    void dictionaryLabelsFollowTheEnabledItems() throws Exception {
        assertThat(request("GET", "/dicts/options?codes=common_status", reader, null)
                .getJSONObject("data").getJSONArray("common_status").size()).isEqualTo(2);
        assertThat(dictService.optionsOf("common_status")).hasSize(2);
        assertThat(dictService.optionsOf("common_status").get(0).labelEn()).isEqualTo("Enabled");
    }

    private Map<String, Object> type(String code, String name) {
        Map<String, Object> data = new HashMap<>();
        data.put("dictCode", code);
        data.put("dictName", name);
        data.put("dictNameEn", "Gender");
        data.put("status", 1);
        data.put("sortOrder", 0);
        data.put("remark", "测试字典");
        return data;
    }

    private Map<String, Object> item(String value, String label) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemValue", value);
        data.put("itemLabel", label);
        data.put("itemLabelEn", label);
        data.put("status", 1);
        data.put("sortOrder", 9);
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
