package com.fourdspace.admin.controller.system.log;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.system.log.LoginLogQuery;
import com.fourdspace.admin.entity.system.log.SysLoginLog;
import com.fourdspace.admin.service.system.log.SysLoginLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SaCheckLogin
@Tag(name = "登录日志", description = "登录日志查询、详情、删除、清理与导出")
@RestController
@RequestMapping("/login-logs")
@RequiredArgsConstructor
public class SysLoginLogController {

    private final SysLoginLogService loginLogService;

    @Operation(summary = "分页查询登录日志")
    @SaCheckPermission("login-log:list")
    @GetMapping("/page")
    public R<IPage<SysLoginLog>> page(LoginLogQuery query) {
        return R.ok(loginLogService.page(query));
    }

    @Operation(summary = "登录日志详情")
    @SaCheckPermission("login-log:list")
    @GetMapping("/{id}")
    public R<SysLoginLog> detail(@PathVariable long id) {
        return R.ok(loginLogService.detail(id));
    }

    @Operation(summary = "删除单条登录日志")
    @SaCheckPermission("login-log:delete")
    @OperLog(module = "登录日志", action = "删除登录日志", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(loginLogService.delete(id));
    }

    @Operation(summary = "按筛选条件清理登录日志，无条件时清空全部")
    @SaCheckPermission("login-log:clean")
    @OperLog(module = "登录日志", action = "清理登录日志", type = OperType.DELETE)
    @DeleteMapping("/clean")
    public R<Integer> clean(LoginLogQuery query) {
        return R.ok(loginLogService.clean(query));
    }

    @Operation(summary = "按筛选条件导出登录日志（CSV）")
    @SaCheckPermission("login-log:export")
    @OperLog(module = "登录日志", action = "导出登录日志", type = OperType.EXPORT)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(LoginLogQuery query) {
        return SysOperLogController.csvResponse("login-logs.csv", loginLogService.exportCsv(query));
    }
}
