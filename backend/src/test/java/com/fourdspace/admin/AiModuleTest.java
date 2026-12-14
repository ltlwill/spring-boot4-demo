package com.fourdspace.admin;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AiModuleTest {

    @LocalServerPort
    int port;

    @Autowired
    DataSource dataSource;

    JdbcTemplate jdbc;
    String admin;
    String reader;
    static HttpServer upstream;
    static int upstreamPort;
    static final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final HttpClient client = HttpClient.newHttpClient();

    @BeforeAll
    static void startUpstream() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/v1/chat/completions", exchange -> {
            lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                for (String chunk : List.of("你好", "，世界")) {
                    String payload = "data: {\"choices\":[{\"delta\":{\"content\":\"" + chunk + "\"}}]}\n\n";
                    out.write(payload.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                out.write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (Exception ignored) {
                // 客户端断开时忽略写入失败
            }
        });
        upstream.start();
        upstreamPort = upstream.getAddress().getPort();
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) upstream.stop(0);
    }

    @BeforeEach
    void reset() {
        runScript("rbac-fixture.sql");
        runScript("ai-fixture.sql");
        lastAuthorization.set(null);
        jdbc = new JdbcTemplate(dataSource);
        admin = StpUtil.getStpLogic().createLoginSession(1L);
        reader = StpUtil.getStpLogic().createLoginSession(2L);
    }

    @Test
    void providerKeyIsEncryptedMaskedAndEditable() throws Exception {
        assertCode(request("POST", "/ai/providers", admin, provider("mock", "Mock AI", "sk-test-1234")), 200);
        JSONObject page = request("GET", "/ai/providers/page?providerCode=mock", admin, null).getJSONObject("data");
        assertThat(page.getLong("total")).isEqualTo(1);
        JSONObject record = page.getJSONArray("records").getJSONObject(0);
        long id = record.getLong("id");
        assertThat(record.getStr("apiKeyMasked")).isEqualTo("****1234");
        assertThat(record.getBool("hasApiKey")).isTrue();
        assertThat(record.getLong("modelCount")).isZero();

        String cipher = jdbc.queryForObject(
                "SELECT api_key_cipher FROM ai_provider WHERE id = ?", String.class, id);
        assertThat(cipher).isNotBlank().doesNotContain("sk-test-1234");

        Map<String, Object> rename = provider("mock", "Mock AI 2", "");
        rename.put("id", id);
        assertCode(request("PUT", "/ai/providers", admin, rename), 200);
        JSONObject kept = firstRecord("mock");
        assertThat(kept.getStr("providerName")).isEqualTo("Mock AI 2");
        assertThat(kept.getStr("apiKeyMasked")).isEqualTo("****1234");

        Map<String, Object> rekey = provider("mock", "Mock AI 2", "sk-new-5678");
        rekey.put("id", id);
        assertCode(request("PUT", "/ai/providers", admin, rekey), 200);
        assertThat(firstRecord("mock").getStr("apiKeyMasked")).isEqualTo("****5678");

        Map<String, Object> clear = provider("mock", "Mock AI 2", "");
        clear.put("id", id);
        clear.put("clearApiKey", true);
        assertCode(request("PUT", "/ai/providers", admin, clear), 200);
        JSONObject cleared = firstRecord("mock");
        assertThat(cleared.getBool("hasApiKey")).isFalse();
        assertThat(cleared.getStr("apiKeyMasked")).isNull();

        assertThat(request("POST", "/ai/providers", admin, provider("mock", "重复", "")).getInt("code"))
                .isNotEqualTo(200);
        assertThat(request("POST", "/ai/providers", admin, provider("Bad Code", "非法", "")).getInt("code"))
                .isNotEqualTo(200);

        assertCode(request("POST", "/ai/providers/" + id + "/models", admin,
                model("mock-chat", "Mock Chat")), 200);
        JSONArray models = request("GET", "/ai/providers/" + id + "/models", admin, null).getJSONArray("data");
        assertThat(models.size()).isEqualTo(1);
        assertThat(firstRecord("mock").getLong("modelCount")).isEqualTo(1);
        assertThat(request("POST", "/ai/providers/" + id + "/models", admin,
                model("mock-chat", "重复模型")).getInt("code")).isNotEqualTo(200);

        assertCode(request("DELETE", "/ai/providers/" + id, admin, null), 200);
        assertThat(request("GET", "/ai/providers/page?providerCode=mock", admin, null)
                .getJSONObject("data").getLong("total")).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_model WHERE provider_id = ? AND deleted = 0", Long.class, id)).isZero();
    }

    @Test
    void providerLogoIsStoredValidatedAndExposed() throws Exception {
        Map<String, Object> create = provider("logo", "Logo AI", "");
        create.put("logoUrl", "  https://cdn.example.com/logo.svg  ");
        assertCode(request("POST", "/ai/providers", admin, create), 200);
        JSONObject record = firstRecord("logo");
        long id = record.getLong("id");
        assertThat(record.getStr("logoUrl")).isEqualTo("https://cdn.example.com/logo.svg");

        assertCode(request("POST", "/ai/providers/" + id + "/models", admin,
                model("logo-chat", "Logo Chat")), 200);
        JSONArray available = request("GET", "/ai/providers/available", admin, null).getJSONArray("data");
        assertThat(available.getJSONObject(0).getStr("logoUrl")).isEqualTo("https://cdn.example.com/logo.svg");

        Map<String, Object> update = provider("logo", "Logo AI", "");
        update.put("id", id);
        update.put("logoUrl", "/provider-logos/local.png");
        assertCode(request("PUT", "/ai/providers", admin, update), 200);
        assertThat(firstRecord("logo").getStr("logoUrl")).isEqualTo("/provider-logos/local.png");

        Map<String, Object> clear = provider("logo", "Logo AI", "");
        clear.put("id", id);
        clear.put("logoUrl", "   ");
        assertCode(request("PUT", "/ai/providers", admin, clear), 200);
        assertThat(firstRecord("logo").getStr("logoUrl")).isNull();

        for (String invalid : List.of("javascript:alert(1)", "data:image/png;base64,AAAA",
                "ftp://example.com/a.png", "cdn.example.com/a.png")) {
            Map<String, Object> bad = provider("bad-logo", "Bad", "");
            bad.put("logoUrl", invalid);
            assertThat(request("POST", "/ai/providers", admin, bad).getInt("code")).as(invalid).isNotEqualTo(200);
        }

        Map<String, Object> tooLong = provider("long-logo", "Long", "");
        tooLong.put("logoUrl", "https://cdn.example.com/" + "a".repeat(300));
        assertThat(request("POST", "/ai/providers", admin, tooLong).getInt("code")).isNotEqualTo(200);
    }

    @Test
    void streamingChatEmitsSseAndPersistsMessages() throws Exception {
        assertCode(request("POST", "/ai/providers", admin, provider("mock", "Mock AI", "sk-stream-test")), 200);
        long providerId = firstRecord("mock").getLong("id");
        assertCode(request("POST", "/ai/providers/" + providerId + "/models", admin,
                model("mock-chat", "Mock Chat")), 200);
        long modelId = request("GET", "/ai/providers/" + providerId + "/models", admin, null)
                .getJSONArray("data").getJSONObject(0).getLong("id");

        JSONArray available = request("GET", "/ai/providers/available", admin, null).getJSONArray("data");
        assertThat(available.size()).isEqualTo(1);
        assertThat(available.getJSONObject(0).getJSONArray("models").getJSONObject(0).getStr("modelCode"))
                .isEqualTo("mock-chat");

        Map<String, Object> chat = new HashMap<>();
        chat.put("modelId", modelId);
        chat.put("content", "你好");
        HttpRequest streamRequest = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/ai/chat/stream"))
                .header("Content-Type", "application/json")
                .header(StpUtil.getTokenName(), admin)
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(chat)))
                .build();
        HttpResponse<String> response = client.send(streamRequest, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("text/event-stream");
        assertThat(lastAuthorization.get()).isEqualTo("Bearer sk-stream-test");

        List<SseFrame> frames = parseSse(response.body());
        assertThat(frames).extracting(SseFrame::event)
                .containsExactly("start", "delta", "delta", "done");
        String content = frames.stream().filter(frame -> "delta".equals(frame.event()))
                .map(frame -> JSONUtil.parseObj(frame.data()).getStr("content"))
                .reduce("", String::concat);
        assertThat(content).isEqualTo("你好，世界");
        JSONObject done = JSONUtil.parseObj(frames.get(3).data());
        long conversationId = done.getLong("conversationId");
        assertThat(conversationId).isPositive();

        JSONArray conversations = request("GET", "/ai/conversations", admin, null).getJSONArray("data");
        assertThat(conversations.size()).isEqualTo(1);
        assertThat(conversations.getJSONObject(0).getStr("title")).isEqualTo("你好");
        assertThat(conversations.getJSONObject(0).getLong("id")).isEqualTo(conversationId);

        JSONArray messages = request("GET", "/ai/conversations/" + conversationId + "/messages", admin, null)
                .getJSONArray("data");
        assertThat(messages.size()).isEqualTo(2);
        assertThat(messages.getJSONObject(0).getStr("role")).isEqualTo("user");
        assertThat(messages.getJSONObject(1).getStr("role")).isEqualTo("assistant");
        assertThat(messages.getJSONObject(1).getStr("content")).isEqualTo("你好，世界");
        assertThat(messages.getJSONObject(1).getStr("status")).isEqualTo("success");
        assertThat(messages.getJSONObject(1).getStr("modelCode")).isEqualTo("mock-chat");

        long userMessageId = messages.getJSONObject(0).getLong("id");
        long assistantMessageId = messages.getJSONObject(1).getLong("id");
        assertThat(JSONUtil.parseObj(frames.get(0).data()).getLong("userMessageId")).isEqualTo(userMessageId);

        assertThat(request("DELETE", "/ai/messages/" + assistantMessageId, admin, null).getInt("code"))
                .isNotEqualTo(200);
        assertThat(request("DELETE", "/ai/messages/" + userMessageId, reader, null).getInt("code"))
                .isEqualTo(403);
        assertCode(request("DELETE", "/ai/messages/" + userMessageId, admin, null), 200);
        JSONArray remaining = request("GET", "/ai/conversations/" + conversationId + "/messages", admin, null)
                .getJSONArray("data");
        assertThat(remaining.size()).isEqualTo(1);
        assertThat(remaining.getJSONObject(0).getStr("role")).isEqualTo("assistant");
        assertThat(request("DELETE", "/ai/messages/" + userMessageId, admin, null).getInt("code"))
                .isNotEqualTo(200);

        Map<String, Object> rename = new HashMap<>();
        rename.put("title", "  我的会话  ");
        assertCode(request("PUT", "/ai/conversations/" + conversationId + "/title", admin, rename), 200);
        assertThat(request("GET", "/ai/conversations", admin, null).getJSONArray("data")
                .getJSONObject(0).getStr("title")).isEqualTo("我的会话");
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/title", reader, rename)
                .getInt("code")).isEqualTo(403);
        assertThat(request("PUT", "/ai/conversations/99999/title", admin, rename).getInt("code"))
                .isNotEqualTo(200);
        Map<String, Object> blank = new HashMap<>();
        blank.put("title", "   ");
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/title", admin, blank)
                .getInt("code")).isNotEqualTo(200);
        Map<String, Object> tooLong = new HashMap<>();
        tooLong.put("title", "超".repeat(51));
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/title", admin, tooLong)
                .getInt("code")).isNotEqualTo(200);

        assertThat(request("GET", "/ai/conversations/99999/messages", admin, null).getInt("code"))
                .isNotEqualTo(200);
        assertCode(request("DELETE", "/ai/conversations/" + conversationId, admin, null), 200);
        assertThat(request("GET", "/ai/conversations", admin, null).getJSONArray("data")).isEmpty();
    }

    @Test
    void conversationModelCanBeUpdatedAndStaleModelsAreRejected() throws Exception {
        assertCode(request("POST", "/ai/providers", admin, provider("mock", "Mock AI", "sk-test-1234")), 200);
        long providerId = firstRecord("mock").getLong("id");
        assertCode(request("POST", "/ai/providers/" + providerId + "/models", admin,
                model("mock-chat", "Mock Chat")), 200);
        assertCode(request("POST", "/ai/providers/" + providerId + "/models", admin,
                model("mock-chat-2", "Mock Chat 2")), 200);
        long model1 = modelId(providerId, "mock-chat");
        long model2 = modelId(providerId, "mock-chat-2");
        long conversationId = createConversation(model1);

        Map<String, Object> update = new HashMap<>();
        update.put("modelId", model2);
        assertCode(request("PUT", "/ai/conversations/" + conversationId + "/model", admin, update), 200);
        assertThat(request("GET", "/ai/conversations", admin, null).getJSONArray("data")
                .getJSONObject(0).getLong("modelId")).isEqualTo(model2);

        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/model", reader, update)
                .getInt("code")).isEqualTo(403);
        assertThat(request("PUT", "/ai/conversations/99999/model", admin, update).getInt("code"))
                .isNotEqualTo(200);

        Map<String, Object> disabledModel = model("mock-chat-2", "Mock Chat 2");
        disabledModel.put("id", model2);
        disabledModel.put("enabled", 0);
        assertCode(request("PUT", "/ai/providers/" + providerId + "/models", admin, disabledModel), 200);
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/model", admin, update)
                .getInt("code")).isNotEqualTo(200);
        // 模型停用后会话仍保留原记录，由前端感知不可用后回退
        assertThat(request("GET", "/ai/conversations", admin, null).getJSONArray("data")
                .getJSONObject(0).getLong("modelId")).isEqualTo(model2);

        Map<String, Object> missing = new HashMap<>();
        missing.put("modelId", 99999);
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/model", admin, missing)
                .getInt("code")).isNotEqualTo(200);
        Map<String, Object> invalid = new HashMap<>();
        invalid.put("modelId", -1);
        assertThat(request("PUT", "/ai/conversations/" + conversationId + "/model", admin, invalid)
                .getInt("code")).isNotEqualTo(200);
    }

    @Test
    void permissionsAreEnforced() throws Exception {
        assertCode(request("GET", "/ai/conversations", null, null), 401);
        assertThat(request("GET", "/ai/conversations", reader, null).getInt("code")).isEqualTo(403);
        assertThat(request("GET", "/ai/providers/page", reader, null).getInt("code")).isEqualTo(403);
        assertThat(request("POST", "/ai/providers", reader, provider("x", "X", "")).getInt("code"))
                .isEqualTo(403);
        assertCode(request("GET", "/ai/providers/available", reader, null), 200);
        assertThat(request("GET", "/ai/providers/available", reader, null)
                .getJSONArray("data")).isEmpty();
        Map<String, Object> chat = new HashMap<>();
        chat.put("modelId", 1);
        chat.put("content", "你好");
        assertThat(request("POST", "/ai/chat/stream", reader, chat).getInt("code")).isEqualTo(403);
        assertThat(request("POST", "/ai/providers/99999/test", reader, null).getInt("code")).isEqualTo(403);
    }

    private JSONObject firstRecord(String code) throws Exception {
        JSONObject page = request("GET", "/ai/providers/page?providerCode=" + code, admin, null).getJSONObject("data");
        assertThat(page.getJSONArray("records")).isNotEmpty();
        return page.getJSONArray("records").getJSONObject(0);
    }

    private long modelId(long providerId, String modelCode) throws Exception {
        JSONArray models = request("GET", "/ai/providers/" + providerId + "/models", admin, null)
                .getJSONArray("data");
        for (int i = 0; i < models.size(); i++) {
            if (modelCode.equals(models.getJSONObject(i).getStr("modelCode"))) {
                return models.getJSONObject(i).getLong("id");
            }
        }
        throw new AssertionError("model not found: " + modelCode);
    }

    private long createConversation(long modelId) throws Exception {
        Map<String, Object> chat = new HashMap<>();
        chat.put("modelId", modelId);
        chat.put("content", "你好");
        HttpRequest streamRequest = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/ai/chat/stream"))
                .header("Content-Type", "application/json")
                .header(StpUtil.getTokenName(), admin)
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(chat)))
                .build();
        HttpResponse<String> response = client.send(streamRequest, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        List<SseFrame> frames = parseSse(response.body());
        return JSONUtil.parseObj(frames.get(frames.size() - 1).data()).getLong("conversationId");
    }

    private Map<String, Object> provider(String code, String name, String apiKey) {
        Map<String, Object> data = new HashMap<>();
        data.put("providerCode", code);
        data.put("providerName", name);
        data.put("baseUrl", "http://127.0.0.1:" + upstreamPort + "/v1/");
        data.put("apiKey", apiKey);
        data.put("enabled", 1);
        data.put("sortOrder", 0);
        data.put("remark", "测试供应商");
        return data;
    }

    private Map<String, Object> model(String code, String name) {
        Map<String, Object> data = new HashMap<>();
        data.put("modelCode", code);
        data.put("displayName", name);
        data.put("enabled", 1);
        data.put("sortOrder", 0);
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

    private void assertCode(JSONObject response, int expected) {
        assertThat(response.getInt("code")).as(response.toString()).isEqualTo(expected);
    }

    private record SseFrame(String event, String data) {}

    private static List<SseFrame> parseSse(String body) {
        List<SseFrame> frames = new ArrayList<>();
        for (String block : body.split("\n\n")) {
            String event = "message";
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("event:")) {
                    event = line.substring(6).trim();
                } else if (line.startsWith("data:")) {
                    if (!data.isEmpty()) data.append('\n');
                    data.append(line.substring(5).trim());
                }
            }
            if (!data.isEmpty()) frames.add(new SseFrame(event, data.toString()));
        }
        return frames;
    }

    private void runScript(String name) {
        ResourceDatabasePopulator fixture = new ResourceDatabasePopulator(new ClassPathResource(name));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.execute(dataSource);
    }
}
