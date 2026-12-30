package com.fourdspace.admin.service.ai;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.AiProperties;
import com.fourdspace.admin.dto.ai.ChatRequest;
import com.fourdspace.admin.dto.ai.ConversationVO;
import com.fourdspace.admin.entity.ai.AiConversation;
import com.fourdspace.admin.entity.ai.AiMessage;
import com.fourdspace.admin.entity.ai.AiModel;
import com.fourdspace.admin.entity.ai.AiProvider;
import com.fourdspace.admin.mapper.ai.AiConversationMapper;
import com.fourdspace.admin.mapper.ai.AiMessageMapper;
import com.fourdspace.admin.mapper.ai.AiModelMapper;
import com.fourdspace.admin.mapper.ai.AiProviderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.Closeable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * AI 流式对话：会话与消息落库、上下文组装、SSE 推送。
 *
 * <p>SSE 事件：start（会话信息）、delta（增量内容）、done（完成）、error（失败）。
 * 客户端断开时中断上游并保存已生成的部分内容（status=interrupted）。</p>
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
public class AiChatService {

    private static final long EMITTER_TIMEOUT_MS = 10 * 60 * 1000L;
    private static final long HEARTBEAT_SECONDS = 15;
    private static final int MAX_TITLE_LENGTH = 20;
    private static final int MAX_RENAME_TITLE_LENGTH = 50;
    private static final int MAX_CONVERSATIONS = 100;
    private static final int MAX_MESSAGES = 500;

    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String STATUS_SUCCESS = "success";
    private static final String STATUS_ERROR = "error";
    private static final String STATUS_INTERRUPTED = "interrupted";

    private final AiProviderMapper providerMapper;
    private final AiModelMapper modelMapper;
    private final AiConversationMapper conversationMapper;
    private final AiMessageMapper messageMapper;
    private final AiUpstreamClient upstreamClient;
    private final AiKeyCipher keyCipher;
    private final AiProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final ScheduledExecutorService heartbeatScheduler;

    public AiChatService(AiProviderMapper providerMapper,
                         AiModelMapper modelMapper,
                         AiConversationMapper conversationMapper,
                         AiMessageMapper messageMapper,
                         AiUpstreamClient upstreamClient,
                         AiKeyCipher keyCipher,
                         AiProperties properties,
                         @Qualifier("aiTaskExecutor") ThreadPoolTaskExecutor executor,
                         @Qualifier("aiHeartbeatScheduler") ScheduledExecutorService heartbeatScheduler) {
        this.providerMapper = providerMapper;
        this.modelMapper = modelMapper;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.upstreamClient = upstreamClient;
        this.keyCipher = keyCipher;
        this.properties = properties;
        this.executor = executor;
        this.heartbeatScheduler = heartbeatScheduler;
    }

    private record PreparedChat(long conversationId, long userId, String title, long modelId,
                                long userMessageId,
                                String baseUrl, String apiKey, String modelCode,
                                List<AiUpstreamClient.ChatTurn> messages) {}

    private record AvailableModel(AiModel model, AiProvider provider) {}

    /* ------------------------------------------------------------------
     * 会话管理
     * ------------------------------------------------------------------ */

    public List<ConversationVO> conversations() {
        return conversations(null);
    }

    /** 当前用户的会话列表，可按标题或消息内容搜索 */
    public List<ConversationVO> conversations(String keyword) {
        long userId = StpUtil.getLoginIdAsLong();
        String normalized = StrUtil.trimToNull(keyword);
        var query = Wrappers.<AiConversation>lambdaQuery().eq(AiConversation::getUserId, userId);
        if (normalized != null) {
            String pattern = likePattern(normalized);
            List<Long> matchedIds = messageMapper.selectObjs(Wrappers.<AiMessage>lambdaQuery()
                            .select(AiMessage::getConversationId)
                            .apply("content LIKE {0} ESCAPE '!'", pattern)
                            .groupBy(AiMessage::getConversationId)
                            .last("LIMIT " + MAX_CONVERSATIONS))
                    .stream()
                    .filter(Objects::nonNull)
                    .map(item -> ((Number) item).longValue())
                    .toList();
            query.and(wrapper -> {
                wrapper.apply("title LIKE {0} ESCAPE '!'", pattern);
                if (!matchedIds.isEmpty()) {
                    wrapper.or().in(AiConversation::getId, matchedIds);
                }
            });
        }
        return conversationMapper.selectList(query
                        .orderByDesc(AiConversation::getLastMessageTime)
                        .orderByDesc(AiConversation::getId)
                        .last("LIMIT " + MAX_CONVERSATIONS))
                .stream()
                .map(item -> new ConversationVO(item.getId(), item.getTitle(), item.getModelId(),
                        item.getLastMessageTime(), item.getCreateTime()))
                .toList();
    }

    private static String likePattern(String keyword) {
        String escaped = keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }

    public List<AiMessage> messages(long conversationId) {
        requireOwnConversation(conversationId, StpUtil.getLoginIdAsLong());
        return messageMapper.selectList(Wrappers.<AiMessage>lambdaQuery()
                .eq(AiMessage::getConversationId, conversationId)
                .orderByAsc(AiMessage::getId)
                .last("LIMIT " + MAX_MESSAGES));
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateConversationModel(long conversationId, long modelId) {
        requireOwnConversation(conversationId, StpUtil.getLoginIdAsLong());
        requireAvailableModel(modelId);
        return conversationMapper.update(null, Wrappers.<AiConversation>lambdaUpdate()
                .eq(AiConversation::getId, conversationId)
                .set(AiConversation::getModelId, modelId)) > 0;
    }

    /** 重命名自己的会话；自动标题只在新建会话时生成，重命名后不会被后续消息覆盖 */
    @Transactional(rollbackFor = Exception.class)
    public boolean renameConversation(long conversationId, String title) {
        requireOwnConversation(conversationId, StpUtil.getLoginIdAsLong());
        String normalized = title.replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) throw new BusinessException("会话标题不能为空");
        if (normalized.codePointCount(0, normalized.length()) > MAX_RENAME_TITLE_LENGTH) {
            throw new BusinessException("会话标题不能超过" + MAX_RENAME_TITLE_LENGTH + "个字符");
        }
        return conversationMapper.update(null, Wrappers.<AiConversation>lambdaUpdate()
                .eq(AiConversation::getId, conversationId)
                .set(AiConversation::getTitle, normalized)) > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeConversation(long conversationId) {
        requireOwnConversation(conversationId, StpUtil.getLoginIdAsLong());
        messageMapper.delete(Wrappers.<AiMessage>lambdaQuery()
                .eq(AiMessage::getConversationId, conversationId));
        return conversationMapper.deleteById(conversationId) > 0;
    }

    /** 仅允许删除自己会话中的用户消息；其后的 AI 回复保留，会话本身不删除 */
    @Transactional(rollbackFor = Exception.class)
    public boolean removeMessage(long messageId) {
        long userId = StpUtil.getLoginIdAsLong();
        AiMessage message = messageMapper.selectById(messageId);
        if (message == null) throw new BusinessException("消息不存在或已删除");
        requireOwnConversation(message.getConversationId(), userId);
        if (!ROLE_USER.equals(message.getRole())) {
            throw new BusinessException("只能删除自己发送的消息");
        }
        if (messageMapper.deleteById(messageId) <= 0) return false;

        List<AiMessage> latest = messageMapper.selectList(Wrappers.<AiMessage>lambdaQuery()
                .eq(AiMessage::getConversationId, message.getConversationId())
                .orderByDesc(AiMessage::getId)
                .last("LIMIT 1"));
        if (!latest.isEmpty() && latest.get(0).getCreateTime() != null) {
            conversationMapper.update(null, Wrappers.<AiConversation>lambdaUpdate()
                    .eq(AiConversation::getId, message.getConversationId())
                    .set(AiConversation::getLastMessageTime, latest.get(0).getCreateTime()));
        }
        return true;
    }

    /* ------------------------------------------------------------------
     * 流式对话
     * ------------------------------------------------------------------ */

    public SseEmitter stream(ChatRequest request) {
        PreparedChat chat = prepare(request);
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        AtomicBoolean finished = new AtomicBoolean();
        AtomicBoolean clientGone = new AtomicBoolean();
        AtomicReference<Closeable> upstream = new AtomicReference<>();
        Runnable disconnect = () -> {
            clientGone.set(true);
            closeQuietly(upstream.get());
        };
        emitter.onTimeout(disconnect);
        emitter.onError(error -> disconnect.run());
        emitter.onCompletion(() -> {
            if (!finished.get()) disconnect.run();
        });
        executor.execute(() -> run(chat, emitter, finished, clientGone, upstream));
        return emitter;
    }

    private void run(PreparedChat chat, SseEmitter emitter, AtomicBoolean finished,
                     AtomicBoolean clientGone, AtomicReference<Closeable> upstream) {
        long started = System.currentTimeMillis();
        StringBuilder content = new StringBuilder();
        String status = STATUS_SUCCESS;
        String errorMessage = null;
        AtomicReference<Integer> promptTokens = new AtomicReference<>();
        AtomicReference<Integer> completionTokens = new AtomicReference<>();
        boolean startSent = send(emitter, "start", Map.of(
                "conversationId", chat.conversationId(),
                "userMessageId", chat.userMessageId(),
                "title", chat.title(),
                "modelId", chat.modelId()));
        ScheduledFuture<?> heartbeat = heartbeatScheduler.scheduleAtFixedRate(() -> {
            if (finished.get()) return;
            try {
                emitter.send(SseEmitter.event().comment("ping"));
            } catch (Exception e) {
                clientGone.set(true);
                closeQuietly(upstream.get());
            }
        }, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);

        try {
            if (!startSent) {
                clientGone.set(true);
                throw new AiUpstreamClient.CancelledException();
            }
            upstreamClient.stream(chat.baseUrl(), chat.apiKey(), chat.modelCode(), chat.messages(),
                    properties.getRequestTimeoutSeconds(),
                    delta -> {
                        if (clientGone.get()) throw new AiUpstreamClient.CancelledException();
                        content.append(delta);
                        if (!send(emitter, "delta", Map.of("content", delta))) {
                            clientGone.set(true);
                            throw new AiUpstreamClient.CancelledException();
                        }
                    },
                    clientGone::get,
                    body -> upstream.set(body),
                    (prompt, completion) -> {
                        promptTokens.set(prompt);
                        completionTokens.set(completion);
                    });
            if (content.isEmpty()) {
                status = STATUS_ERROR;
                errorMessage = "模型未返回任何内容";
            }
        } catch (AiUpstreamClient.CancelledException e) {
            status = clientGone.get() ? STATUS_INTERRUPTED : STATUS_ERROR;
            if (!clientGone.get()) errorMessage = "生成已取消";
        } catch (BusinessException e) {
            status = STATUS_ERROR;
            errorMessage = e.getMessage();
            if (clientGone.get()) status = STATUS_INTERRUPTED;
        } catch (Exception e) {
            if (clientGone.get()) {
                status = STATUS_INTERRUPTED;
            } else {
                status = STATUS_ERROR;
                errorMessage = "调用模型失败：" + AiUpstreamClient.rootMessage(e);
            }
            log.warn("AI 流式对话异常, conversationId={}, model={}", chat.conversationId(), chat.modelCode(), e);
        } finally {
            heartbeat.cancel(false);
            closeQuietly(upstream.get());
            int latency = (int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - started);
            AiMessage saved = saveAssistant(chat, content.toString(), status, latency,
                    promptTokens.get(), completionTokens.get());
            finished.set(true);
            if (!clientGone.get()) {
                if (STATUS_SUCCESS.equals(status)) {
                    Map<String, Object> done = new LinkedHashMap<>();
                    done.put("conversationId", chat.conversationId());
                    done.put("messageId", saved == null ? 0 : saved.getId());
                    done.put("latencyMs", latency);
                    if (promptTokens.get() != null && completionTokens.get() != null) {
                        done.put("promptTokens", promptTokens.get());
                        done.put("completionTokens", completionTokens.get());
                    }
                    send(emitter, "done", done);
                } else {
                    send(emitter, "error", Map.of(
                            "conversationId", chat.conversationId(),
                            "message", errorMessage == null ? "生成失败" : errorMessage));
                }
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                    // 容器已因超时或断开关闭连接
                }
            }
        }
    }

    private PreparedChat prepare(ChatRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        AvailableModel available = requireAvailableModel(request.modelId());
        AiModel model = available.model();
        AiProvider provider = available.provider();
        String apiKey = null;
        if (StrUtil.isNotBlank(provider.getApiKeyCipher())) {
            apiKey = keyCipher.decrypt(provider.getApiKeyCipher());
        }

        AiConversation conversation;
        AiMessage userMessage;
        Long retryUserMessageId = request.retryUserMessageId();
        if (retryUserMessageId != null) {
            if (request.conversationId() == null) {
                throw new BusinessException("重试请求缺少会话标识");
            }
            conversation = requireOwnConversation(request.conversationId(), userId);
            userMessage = messageMapper.selectById(retryUserMessageId);
            if (userMessage == null
                    || !Objects.equals(userMessage.getConversationId(), conversation.getId())
                    || !ROLE_USER.equals(userMessage.getRole())) {
                throw new BusinessException("待重试的消息不存在");
            }
            long newerUserMessages = messageMapper.selectCount(Wrappers.<AiMessage>lambdaQuery()
                    .eq(AiMessage::getConversationId, conversation.getId())
                    .eq(AiMessage::getRole, ROLE_USER)
                    .gt(AiMessage::getId, retryUserMessageId));
            if (newerUserMessages > 0) {
                throw new BusinessException("只能重试最近一条提问");
            }
            List<AiMessage> latestReplies = messageMapper.selectList(Wrappers.<AiMessage>lambdaQuery()
                    .eq(AiMessage::getConversationId, conversation.getId())
                    .eq(AiMessage::getRole, ROLE_ASSISTANT)
                    .gt(AiMessage::getId, retryUserMessageId)
                    .orderByDesc(AiMessage::getId)
                    .last("LIMIT 1"));
            if (!latestReplies.isEmpty() && STATUS_SUCCESS.equals(latestReplies.get(0).getStatus())) {
                throw new BusinessException("该消息已成功回复，无需重试");
            }
            messageMapper.delete(Wrappers.<AiMessage>lambdaQuery()
                    .eq(AiMessage::getConversationId, conversation.getId())
                    .eq(AiMessage::getRole, ROLE_ASSISTANT)
                    .gt(AiMessage::getId, retryUserMessageId)
                    .ne(AiMessage::getStatus, STATUS_SUCCESS));
        } else {
            String content = request.content() == null ? "" : request.content().trim();
            if (content.isEmpty()) throw new BusinessException("消息内容不能为空");
            if (request.conversationId() != null) {
                conversation = requireOwnConversation(request.conversationId(), userId);
            } else {
                conversation = new AiConversation();
                conversation.setUserId(userId);
                conversation.setTitle(titleOf(content));
                conversation.setModelId(model.getId());
                conversation.setLastMessageTime(LocalDateTime.now());
                conversationMapper.insert(conversation);
            }
            userMessage = new AiMessage();
            userMessage.setConversationId(conversation.getId());
            userMessage.setRole(ROLE_USER);
            userMessage.setContent(content);
            userMessage.setStatus(STATUS_SUCCESS);
            messageMapper.insert(userMessage);
        }

        conversationMapper.update(null, Wrappers.<AiConversation>lambdaUpdate()
                .eq(AiConversation::getId, conversation.getId())
                .set(AiConversation::getModelId, model.getId())
                .set(AiConversation::getLastMessageTime, LocalDateTime.now()));

        int limit = Math.max(1, properties.getContextMessages());
        var contextQuery = Wrappers.<AiMessage>lambdaQuery()
                .eq(AiMessage::getConversationId, conversation.getId());
        if (retryUserMessageId != null) {
            contextQuery.le(AiMessage::getId, retryUserMessageId);
        }
        List<AiMessage> recent = messageMapper.selectList(contextQuery
                .orderByDesc(AiMessage::getId)
                .last("LIMIT " + limit));
        Collections.reverse(recent);

        List<AiUpstreamClient.ChatTurn> turns = new ArrayList<>();
        if (StrUtil.isNotBlank(properties.getSystemPrompt())) {
            turns.add(new AiUpstreamClient.ChatTurn("system", properties.getSystemPrompt().trim()));
        }
        for (AiMessage message : recent) {
            if (ROLE_ASSISTANT.equals(message.getRole()) && !STATUS_SUCCESS.equals(message.getStatus())) {
                continue;
            }
            turns.add(new AiUpstreamClient.ChatTurn(message.getRole(), message.getContent()));
        }
        return new PreparedChat(conversation.getId(), userId, conversation.getTitle(), model.getId(),
                userMessage.getId(),
                provider.getBaseUrl(), apiKey, model.getModelCode(), turns);
    }

    private AiMessage saveAssistant(PreparedChat chat, String content, String status, int latency,
                                    Integer promptTokens, Integer completionTokens) {
        AiMessage message = new AiMessage();
        message.setConversationId(chat.conversationId());
        message.setRole(ROLE_ASSISTANT);
        message.setContent(content == null ? "" : content);
        message.setModelCode(chat.modelCode());
        message.setPromptTokens(promptTokens);
        message.setCompletionTokens(completionTokens);
        message.setLatencyMs(latency);
        message.setStatus(status);
        messageMapper.insert(message);
        conversationMapper.update(null, Wrappers.<AiConversation>lambdaUpdate()
                .eq(AiConversation::getId, chat.conversationId())
                .set(AiConversation::getLastMessageTime, LocalDateTime.now()));
        return message;
    }

    private AvailableModel requireAvailableModel(long modelId) {
        AiModel model = modelMapper.selectById(modelId);
        if (model == null || !Objects.equals(model.getEnabled(), 1)) {
            throw new BusinessException("模型不存在或已停用");
        }
        AiProvider provider = providerMapper.selectById(model.getProviderId());
        if (provider == null || !Objects.equals(provider.getEnabled(), 1)) {
            throw new BusinessException("模型供应商不存在或已停用");
        }
        return new AvailableModel(model, provider);
    }

    private AiConversation requireOwnConversation(long conversationId, long userId) {
        AiConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null || !Objects.equals(conversation.getUserId(), userId)) {
            throw new BusinessException("会话不存在或已删除");
        }
        return conversation;
    }

    private static String titleOf(String content) {
        String flat = content.replaceAll("\\s+", " ").trim();
        if (flat.codePointCount(0, flat.length()) <= MAX_TITLE_LENGTH) return flat;
        return flat.substring(0, flat.offsetByCodePoints(0, MAX_TITLE_LENGTH));
    }

    private static boolean send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(JSONUtil.toJsonStr(data), MediaType.TEXT_PLAIN));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
            // 上游流已关闭
        }
    }
}
