package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONArray;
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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FileModuleTest {

    private static final String SIGN_SECRET = "test-file-sign-secret";

    @LocalServerPort
    int port;

    @Autowired
    DataSource dataSource;

    final HttpClient client = HttpClient.newHttpClient();
    Path baseDir;
    String admin;
    String reader;

    @BeforeEach
    void reset() throws Exception {
        runScript("rbac-fixture.sql");
        runScript("file-fixture.sql");
        baseDir = Path.of(System.getProperty("java.io.tmpdir"), "adm-file-test");
        if (Files.exists(baseDir)) {
            try (Stream<Path> paths = Files.walk(baseDir)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                        // 清理失败不影响用例
                    }
                });
            }
        }
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void uploadStoresFileAndExposesMetadata() throws Exception {
        byte[] content = "你好，世界".getBytes(StandardCharsets.UTF_8);
        JSONObject created = upload(admin, "report.txt", "text/plain", content, "demo", "42");
        assertCode(created, 200);
        JSONObject data = created.getJSONObject("data");
        assertThat(data.getStr("originalName")).isEqualTo("report.txt");
        assertThat(data.getStr("ext")).isEqualTo("txt");
        assertThat(data.getStr("contentType")).isEqualTo("text/plain");
        assertThat(data.getLong("size")).isEqualTo(content.length);
        assertThat(data.getStr("bizType")).isEqualTo("demo");
        assertThat(data.getStr("bizId")).isEqualTo("42");
        assertThat(data.getLong("uploaderId")).isEqualTo(1L);

        String storageKey = data.getStr("storageKey");
        assertThat(storageKey).matches("^\\d{4}/\\d{2}/[0-9a-f]{32}\\.txt$");
        assertThat(storageKey).doesNotContain("report");
        assertThat(Files.readAllBytes(baseDir.resolve(storageKey))).isEqualTo(content);

        JSONObject page = request("GET", "/files/page?originalName=repo", admin, null).getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        assertThat(page.getJSONArray("records").getJSONObject(0).getLong("id")).isEqualTo(data.getLong("id"));
        assertThat(page.getJSONArray("records").getJSONObject(0).getStr("storageKey")).isEqualTo(storageKey);
    }

    @Test
    void uploadSanitizesFileNameAndKeepsUnicode() throws Exception {
        JSONObject traversal = upload(admin, "../evil.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8), null, null);
        assertCode(traversal, 200);
        assertThat(traversal.getJSONObject("data").getStr("originalName")).isEqualTo("evil.txt");
        assertThat(traversal.getJSONObject("data").getStr("storageKey")).doesNotContain("..");

        JSONObject unicode = upload(admin, "测试文档.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8), null, null);
        assertCode(unicode, 200);
        assertThat(unicode.getJSONObject("data").getStr("originalName")).isEqualTo("测试文档.txt");
    }

    @Test
    void uploadRejectsIllegalFiles() throws Exception {
        assertThat(upload(admin, "evil.exe", "application/octet-stream",
                "x".getBytes(StandardCharsets.UTF_8), null, null).getInt("code")).isNotEqualTo(200);
        assertThat(upload(admin, "big.txt", "text/plain",
                "x".repeat(4096).getBytes(StandardCharsets.UTF_8), null, null).getInt("code")).isNotEqualTo(200);
        assertThat(upload(admin, "empty.txt", "text/plain", new byte[0], null, null).getInt("code"))
                .isNotEqualTo(200);
        assertThat(upload(admin, "   ", "text/plain", "x".getBytes(StandardCharsets.UTF_8), null, null)
                .getInt("code")).isNotEqualTo(200);
    }

    @Test
    void previewUrlIsSignedExpiringAndSupportsRange() throws Exception {
        byte[] content = "0123456789".getBytes(StandardCharsets.UTF_8);
        long id = upload(admin, "range.txt", "text/plain", content, null, null).getJSONObject("data").getLong("id");

        JSONObject preview = request("GET", "/files/" + id + "/preview-url", admin, null);
        assertCode(preview, 200);
        String url = preview.getStr("data");
        assertThat(url).startsWith("/api/files/" + id + "/view?").contains("exp=").contains("sig=");

        HttpResponse<byte[]> viewed = getBytes(url, null);
        assertThat(viewed.statusCode()).isEqualTo(200);
        assertThat(viewed.body()).isEqualTo(content);
        assertThat(viewed.headers().firstValue("Content-Type").orElse("")).contains("text/plain");
        assertThat(viewed.headers().firstValue("Content-Disposition").orElse("")).contains("inline");

        HttpResponse<byte[]> partial = getBytes(url, null, "Range", "bytes=0-4");
        assertThat(partial.statusCode()).isEqualTo(206);
        assertThat(partial.body()).isEqualTo("01234".getBytes(StandardCharsets.UTF_8));

        String tampered = url.replaceAll("sig=[0-9a-f]+", "sig=" + "0".repeat(64));
        assertThat(getBytes(tampered, null).statusCode()).isNotEqualTo(200);

        long expired = System.currentTimeMillis() / 1000 - 10;
        assertThat(getBytes("/api/files/" + id + "/view?exp=" + expired + "&sig=" + sign(id, expired), null)
                .statusCode()).isNotEqualTo(200);

        long valid = System.currentTimeMillis() / 1000 + 300;
        assertThat(getBytes("/api/files/" + (id + 1) + "/view?exp=" + valid + "&sig=" + sign(id, valid), null)
                .statusCode()).isNotEqualTo(200);

        assertThat(getBytes(url, reader).statusCode()).isEqualTo(200);
    }

    @Test
    void htmlAndCodeFilesPreviewAsPlainText() throws Exception {
        for (String ext : List.of("html", "js", "css", "java", "cmd", "bat", "json", "yml", "yaml", "sh")) {
            byte[] content = ("<h1>" + ext + "</h1><script>alert(1)</script>").getBytes(StandardCharsets.UTF_8);
            JSONObject created = upload(admin, "sample." + ext, "text/html", content, null, null);
            assertCode(created, 200);
            String url = request("GET", "/files/" + created.getJSONObject("data").getLong("id") + "/preview-url",
                    admin, null).getStr("data");
            HttpResponse<byte[]> viewed = getBytes(url, null);
            assertThat(viewed.statusCode()).as(ext).isEqualTo(200);
            assertThat(viewed.headers().firstValue("Content-Type").orElse("")).as(ext).startsWith("text/plain");
            assertThat(viewed.headers().firstValue("X-Content-Type-Options").orElse("")).as(ext).isEqualTo("nosniff");
            assertThat(viewed.body()).as(ext).isEqualTo(content);
        }
        assertThat(upload(admin, "evil.html.exe", "application/octet-stream",
                "x".getBytes(StandardCharsets.UTF_8), null, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void downloadAndManagementRequirePermissions() throws Exception {
        byte[] content = "download".getBytes(StandardCharsets.UTF_8);
        long id = upload(admin, "download.txt", "text/plain", content, null, null).getJSONObject("data").getLong("id");

        HttpResponse<byte[]> downloaded = getBytes("/files/" + id + "/download", admin);
        assertThat(downloaded.statusCode()).isEqualTo(200);
        assertThat(downloaded.body()).isEqualTo(content);
        assertThat(downloaded.headers().firstValue("Content-Disposition").orElse("")).contains("attachment");

        assertThat(request("GET", "/files/" + id + "/download", null, null).getInt("code")).isEqualTo(401);
        assertThat(request("GET", "/files/" + id + "/download", reader, null).getInt("code")).isEqualTo(403);
        assertThat(request("GET", "/files/page", reader, null).getInt("code")).isEqualTo(403);
        assertThat(request("GET", "/files/" + id + "/preview-url", reader, null).getInt("code")).isEqualTo(403);
        assertThat(upload(reader, "nope.txt", "text/plain", content, null, null).getInt("code")).isEqualTo(403);

        Map<String, Object> rename = new HashMap<>();
        rename.put("originalName", "renamed.txt");
        assertThat(request("PUT", "/files/" + id, reader, rename).getInt("code")).isEqualTo(403);
        assertThat(request("DELETE", "/files/" + id, reader, null).getInt("code")).isEqualTo(403);
    }

    @Test
    void renameAndDeleteUpdateMetadataAndStorage() throws Exception {
        byte[] content = "body".getBytes(StandardCharsets.UTF_8);
        JSONObject created = upload(admin, "old.txt", "text/plain", content, null, null);
        long id = created.getJSONObject("data").getLong("id");
        String storageKey = created.getJSONObject("data").getStr("storageKey");
        String previewUrl = request("GET", "/files/" + id + "/preview-url", admin, null).getStr("data");

        Map<String, Object> rename = new HashMap<>();
        rename.put("originalName", "  新名字.txt  ");
        assertCode(request("PUT", "/files/" + id, admin, rename), 200);
        JSONObject renamed = request("GET", "/files/page?originalName=新名字", admin, null).getJSONObject("data")
                .getJSONArray("records").getJSONObject(0);
        assertThat(renamed.getStr("originalName")).isEqualTo("新名字.txt");
        assertThat(renamed.getStr("storageKey")).isEqualTo(storageKey);
        assertThat(renamed.getStr("ext")).isEqualTo("txt");
        assertThat(getBytes(previewUrl, null).body()).isEqualTo(content);

        Map<String, Object> blank = new HashMap<>();
        blank.put("originalName", "   ");
        assertThat(request("PUT", "/files/" + id, admin, blank).getInt("code")).isNotEqualTo(200);
        Map<String, Object> tooLong = new HashMap<>();
        tooLong.put("originalName", "n".repeat(256));
        assertThat(request("PUT", "/files/" + id, admin, tooLong).getInt("code")).isNotEqualTo(200);
        Map<String, Object> otherExt = new HashMap<>();
        otherExt.put("originalName", "新名字.exe");
        assertThat(request("PUT", "/files/" + id, admin, otherExt).getInt("code")).isNotEqualTo(200);

        assertCode(request("DELETE", "/files/" + id, admin, null), 200);
        assertThat(request("GET", "/files/page", admin, null).getJSONObject("data").getLong("total")).isZero();
        assertThat(Files.exists(baseDir.resolve(storageKey))).isFalse();
        assertThat(getBytes(previewUrl, null).statusCode()).isNotEqualTo(200);
        assertThat(request("DELETE", "/files/" + id, admin, null).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void batchDeleteRemovesSelectedFilesAndSkipsMissing() throws Exception {
        JSONObject first = upload(admin, "batch-a.txt", "text/plain",
                "a".getBytes(StandardCharsets.UTF_8), null, null);
        JSONObject second = upload(admin, "batch-b.txt", "text/plain",
                "b".getBytes(StandardCharsets.UTF_8), null, null);
        JSONObject keep = upload(admin, "batch-c.png", "image/png",
                "c".getBytes(StandardCharsets.UTF_8), null, null);
        long firstId = first.getJSONObject("data").getLong("id");
        long secondId = second.getJSONObject("data").getLong("id");
        String firstKey = first.getJSONObject("data").getStr("storageKey");
        String secondKey = second.getJSONObject("data").getStr("storageKey");
        String keepKey = keep.getJSONObject("data").getStr("storageKey");

        Map<String, Object> body = new HashMap<>();
        body.put("ids", List.of(firstId, firstId, secondId, 999999L));
        JSONObject result = request("POST", "/files/batch-delete", admin, body);
        assertCode(result, 200);
        assertThat(result.getLong("data")).isEqualTo(2L);

        assertThat(Files.exists(baseDir.resolve(firstKey))).isFalse();
        assertThat(Files.exists(baseDir.resolve(secondKey))).isFalse();
        assertThat(Files.exists(baseDir.resolve(keepKey))).isTrue();
        JSONObject page = request("GET", "/files/page", admin, null).getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        assertThat(page.getJSONArray("records").getJSONObject(0).getLong("id"))
                .isEqualTo(keep.getJSONObject("data").getLong("id"));

        Map<String, Object> retry = new HashMap<>();
        retry.put("ids", List.of(firstId));
        JSONObject retried = request("POST", "/files/batch-delete", admin, retry);
        assertCode(retried, 200);
        assertThat(retried.getLong("data")).isZero();

        Map<String, Object> empty = new HashMap<>();
        empty.put("ids", List.of());
        assertThat(request("POST", "/files/batch-delete", admin, empty).getInt("code")).isNotEqualTo(200);
        assertThat(request("POST", "/files/batch-delete", null, body).getInt("code")).isEqualTo(401);
        assertThat(request("POST", "/files/batch-delete", reader, body).getInt("code")).isEqualTo(403);
    }

    @Test
    void uploadConfigExposesLimitsForUploaders() throws Exception {
        JSONObject config = request("GET", "/files/config", admin, null);
        assertCode(config, 200);
        JSONObject data = config.getJSONObject("data");
        assertThat(data.getLong("maxSize")).isEqualTo(2048L);
        assertThat(data.getJSONArray("allowedExts")).contains("txt", "pdf", "html", "js", "css", "java", "cmd", "bat",
                "json", "yml", "yaml", "sh");

        assertThat(request("GET", "/files/config", null, null).getInt("code")).isEqualTo(401);
        assertThat(request("GET", "/files/config", reader, null).getInt("code")).isEqualTo(403);
    }

    @Test
    void pageFiltersByBusinessDimensionAndRejectsBadPaging() throws Exception {
        upload(admin, "a.txt", "text/plain", "a".getBytes(StandardCharsets.UTF_8), "demo", "1");
        upload(admin, "b.txt", "text/plain", "b".getBytes(StandardCharsets.UTF_8), "demo", "2");
        upload(admin, "c.png", "image/png", "c".getBytes(StandardCharsets.UTF_8), "avatar", "1");

        JSONObject demo = request("GET", "/files/page?bizType=demo&bizId=1", admin, null).getJSONObject("data");
        assertThat(demo.getLong("total")).isEqualTo(1);
        assertThat(demo.getJSONArray("records").getJSONObject(0).getStr("originalName")).isEqualTo("a.txt");

        JSONObject byExt = request("GET", "/files/page?ext=png", admin, null).getJSONObject("data");
        assertThat(byExt.getLong("total")).isEqualTo(1);

        JSONObject all = request("GET", "/files/page?current=1&size=2", admin, null).getJSONObject("data");
        assertThat(all.getLong("total")).isEqualTo(3);
        JSONArray records = all.getJSONArray("records");
        assertThat(records.size()).isEqualTo(2);

        assertThat(request("GET", "/files/page?current=0&size=10", admin, null).getInt("code")).isNotEqualTo(200);
        assertThat(request("GET", "/files/page?current=1&size=1000", admin, null).getInt("code")).isNotEqualTo(200);
    }

    private String sign(long id, long exp) {
        return SecureUtil.hmacSha256(SIGN_SECRET.getBytes(StandardCharsets.UTF_8)).digestHex(id + ":" + exp);
    }

    private String base() {
        return "http://127.0.0.1:" + port + "/api";
    }

    private JSONObject request(String method, String path, String token, Object body) throws Exception {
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

    private HttpResponse<byte[]> getBytes(String path, String token, String... extraHeaders) throws Exception {
        String url;
        if (path.startsWith("http")) {
            url = path;
        } else if (path.startsWith("/api/")) {
            url = "http://127.0.0.1:" + port + path;
        } else {
            url = base() + path;
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url));
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
            builder.header(extraHeaders[i], extraHeaders[i + 1]);
        }
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private JSONObject upload(String token, String filename, String contentType, byte[] content,
                              String bizType, String bizId) throws Exception {
        String boundary = "----FileModuleTestBoundary" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
        if (bizType != null) {
            writeField(body, boundary, "bizType", bizType);
        }
        if (bizId != null) {
            writeField(body, boundary, "bizId", bizId);
        }
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + "/files/upload"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        if (token != null) {
            builder.header(StpUtil.getTokenName(), token);
        }
        String response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString()).body();
        return JSONUtil.parseObj(response);
    }

    private void writeField(ByteArrayOutputStream body, String boundary, String name, String value) throws IOException {
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(value.getBytes(StandardCharsets.UTF_8));
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private void assertCode(JSONObject response, int expected) {
        assertThat(response.getInt("code")).as(response.toString()).isEqualTo(expected);
    }

    private void runScript(String name) {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource(name));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
    }
}
