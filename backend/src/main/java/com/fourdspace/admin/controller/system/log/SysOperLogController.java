package com.fourdspace.admin.controller.system.log;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.system.log.OperLogQuery;
import com.fourdspace.admin.entity.system.log.SysOperLog;
import com.fourdspace.admin.service.system.log.SysOperLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@SaCheckLogin
@Tag(name = "操作日志", description = "操作日志查询、详情、删除、清理与导出")
@RestController
@RequestMapping("/oper-logs")
@RequiredArgsConstructor
public class SysOperLogController {

    private final SysOperLogService operLogService;

    @Operation(summary = "分页查询操作日志")
    @SaCheckPermission("oper-log:list")
    @GetMapping("/page")
    public R<IPage<SysOperLog>> page(OperLogQuery query) {
        return R.ok(operLogService.page(query));
    }

    @Operation(summary = "操作日志详情")
    @SaCheckPermission("oper-log:list")
    @GetMapping("/{id}")
    public R<SysOperLog> detail(@PathVariable long id) {
        return R.ok(operLogService.detail(id));
    }

    @Operation(summary = "删除单条操作日志")
    @SaCheckPermission("oper-log:delete")
    @OperLog(module = "操作日志", action = "删除操作日志", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(operLogService.delete(id));
    }

    @Operation(summary = "按筛选条件清理操作日志，无条件时清空全部")
    @SaCheckPermission("oper-log:clean")
    @OperLog(module = "操作日志", action = "清理操作日志", type = OperType.DELETE)
    @DeleteMapping("/clean")
    public R<Integer> clean(OperLogQuery query) {
        return R.ok(operLogService.clean(query));
    }

    @Operation(summary = "按筛选条件导出操作日志（CSV）")
    @SaCheckPermission("oper-log:export")
    @OperLog(module = "操作日志", action = "导出操作日志", type = OperType.EXPORT)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(OperLogQuery query) {
        return csvResponse("oper-logs.csv", operLogService.exportCsv(query));
    }

    static ResponseEntity<byte[]> csvResponse(String filename, byte[] bytes) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentLength(bytes.length);
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }
}
