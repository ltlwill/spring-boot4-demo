package com.fourdspace.admin.controller.ai;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.ai.ChatRequest;
import com.fourdspace.admin.dto.ai.ConversationVO;
import com.fourdspace.admin.dto.ai.RenameConversationRequest;
import com.fourdspace.admin.dto.ai.UpdateConversationModelRequest;
import com.fourdspace.admin.entity.ai.AiMessage;
import com.fourdspace.admin.service.ai.AiChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@SaCheckLogin
@Tag(name = "AI 对话", description = "流式对话与会话历史")
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiChatController {

    private final AiChatService chatService;

    @Operation(summary = "流式对话（SSE）", description = "事件：start / delta / done / error")
    @SaCheckPermission("ai:chat")
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatRequest request) {
        return chatService.stream(request);
    }

    @Operation(summary = "我的会话列表", description = "可选 keyword 按标题或消息内容搜索")
    @SaCheckPermission("ai:chat")
    @GetMapping("/conversations")
    public R<List<ConversationVO>> conversations(@RequestParam(required = false) String keyword) {
        return R.ok(chatService.conversations(keyword));
    }

    @Operation(summary = "会话消息列表")
    @SaCheckPermission("ai:chat")
    @GetMapping("/conversations/{id}/messages")
    public R<List<AiMessage>> messages(@PathVariable long id) {
        return R.ok(chatService.messages(id));
    }

    @Operation(summary = "重命名会话")
    @SaCheckPermission("ai:chat")
    @OperLog(module = "AI 对话", action = "重命名会话", type = OperType.UPDATE)
    @PutMapping("/conversations/{id}/title")
    public R<Boolean> renameConversation(@PathVariable long id, @Valid @RequestBody RenameConversationRequest request) {
        return R.ok(chatService.renameConversation(id, request.title()));
    }

    @Operation(summary = "更新会话所选模型")
    @SaCheckPermission("ai:chat")
    @OperLog(module = "AI 对话", action = "更新会话模型", type = OperType.UPDATE)
    @PutMapping("/conversations/{id}/model")
    public R<Boolean> updateConversationModel(@PathVariable long id,
                                              @Valid @RequestBody UpdateConversationModelRequest request) {
        return R.ok(chatService.updateConversationModel(id, request.modelId()));
    }

    @Operation(summary = "删除会话")
    @SaCheckPermission("ai:chat")
    @OperLog(module = "AI 对话", action = "删除会话", type = OperType.DELETE)
    @DeleteMapping("/conversations/{id}")
    public R<Boolean> removeConversation(@PathVariable long id) {
        return R.ok(chatService.removeConversation(id));
    }

    @Operation(summary = "删除单条用户消息")
    @SaCheckPermission("ai:chat")
    @OperLog(module = "AI 对话", action = "删除消息", type = OperType.DELETE)
    @DeleteMapping("/messages/{id}")
    public R<Boolean> removeMessage(@PathVariable long id) {
        return R.ok(chatService.removeMessage(id));
    }
}
