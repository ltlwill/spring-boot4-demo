package com.fourdspace.admin.controller.system.config;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.SysConfigConstants;
import com.fourdspace.admin.dto.system.config.ConfigUpdateRequest;
import com.fourdspace.admin.dto.system.config.SysConfigVO;
import com.fourdspace.admin.service.system.config.SysConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SaCheckLogin
@Tag(name = "系统设置", description = "系统参数读取与修改")
@RestController
@RequestMapping("/configs")
@RequiredArgsConstructor
public class SysConfigController {

    private final SysConfigService configService;

    @Operation(summary = "按分组查询系统参数")
    @SaCheckPermission(SysConfigConstants.PERMISSION_LIST)
    @GetMapping
    public R<List<SysConfigVO>> list(@RequestParam(required = false) String group) {
        return R.ok(configService.list(group));
    }

    @Operation(summary = "修改系统参数值")
    @SaCheckPermission(SysConfigConstants.PERMISSION_EDIT)
    @OperLog(module = SysConfigConstants.OPER_LOG_MODULE, action = SysConfigConstants.OPER_LOG_ACTION_UPDATE,
            type = OperType.UPDATE)
    @PutMapping("/{key}")
    public R<SysConfigVO> update(@PathVariable String key, @Valid @RequestBody ConfigUpdateRequest request) {
        return R.ok(configService.update(key, request.configValue()));
    }
}
