package com.fourdspace.admin.controller.system.online;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.OnlineConstants;
import com.fourdspace.admin.dto.system.online.OnlineSessionPage;
import com.fourdspace.admin.service.system.online.OnlineSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在线用户与会话管理接口。
 *
 * @author 4dspace
 */
@Tag(name = "在线用户", description = "查看在线会话、强制下线指定会话或用户")
@RestController
@RequestMapping("/online")
@SaCheckLogin
@RequiredArgsConstructor
public class OnlineController {

    private final OnlineSessionService onlineSessionService;

    @Operation(summary = "分页查询在线会话")
    @SaCheckPermission(OnlineConstants.PERMISSION_LIST)
    @GetMapping("/sessions")
    public R<OnlineSessionPage> sessions(@RequestParam(defaultValue = "1") long current,
                                         @RequestParam(defaultValue = "10") long size,
                                         @RequestParam(required = false) String username,
                                         @RequestParam(required = false) String ip) {
        return R.ok(onlineSessionService.page(current, size, username, ip));
    }

    @Operation(summary = "强制下线指定会话")
    @SaCheckPermission(OnlineConstants.PERMISSION_KICKOUT)
    @OperLog(module = OnlineConstants.OPER_LOG_MODULE, action = OnlineConstants.OPER_LOG_ACTION_KICKOUT_SESSION,
            type = OperType.DELETE)
    @DeleteMapping("/sessions/{sessionId}")
    public R<Boolean> kickoutSession(@PathVariable String sessionId) {
        return R.ok(onlineSessionService.kickoutSession(sessionId));
    }

    @Operation(summary = "强制下线指定用户全部会话")
    @SaCheckPermission(OnlineConstants.PERMISSION_KICKOUT)
    @OperLog(module = OnlineConstants.OPER_LOG_MODULE, action = OnlineConstants.OPER_LOG_ACTION_KICKOUT_USER,
            type = OperType.DELETE)
    @DeleteMapping("/users/{userId}/sessions")
    public R<Integer> kickoutUser(@PathVariable long userId) {
        return R.ok(onlineSessionService.kickoutUser(userId));
    }
}
