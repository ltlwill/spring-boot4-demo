package com.fourdspace.admin.controller.ai;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.ai.AvailableProviderVO;
import com.fourdspace.admin.dto.ai.ModelRequest;
import com.fourdspace.admin.dto.ai.ProviderRequest;
import com.fourdspace.admin.dto.ai.ProviderTestVO;
import com.fourdspace.admin.dto.ai.ProviderVO;
import com.fourdspace.admin.entity.ai.AiModel;
import com.fourdspace.admin.service.ai.AiProviderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SaCheckLogin
@Tag(name = "AI 模型配置", description = "供应商与模型管理")
@RestController
@RequestMapping("/ai/providers")
@RequiredArgsConstructor
public class AiProviderController {

    private final AiProviderService providerService;

    @Operation(summary = "对话页可用供应商与模型", description = "仅需登录即可调用，供对话页选择模型")
    @GetMapping("/available")
    public R<List<AvailableProviderVO>> available() {
        return R.ok(providerService.available());
    }

    @Operation(summary = "分页查询供应商")
    @SaCheckPermission("ai:provider:list")
    @GetMapping("/page")
    public R<IPage<ProviderVO>> page(@RequestParam(defaultValue = "1") long current,
                                    @RequestParam(defaultValue = "10") long size,
                                    @RequestParam(required = false) String providerName,
                                    @RequestParam(required = false) String providerCode,
                                    @RequestParam(required = false) Integer enabled) {
        return R.ok(providerService.page(current, size, providerName, providerCode, enabled));
    }

    @Operation(summary = "新增供应商")
    @SaCheckPermission("ai:provider:add")
    @OperLog(module = "AI 模型配置", action = "新增供应商", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody ProviderRequest request) {
        return R.ok(providerService.create(request));
    }

    @Operation(summary = "修改供应商", description = "apiKey 留空表示保持不变，clearApiKey=true 表示清除")
    @SaCheckPermission("ai:provider:update")
    @OperLog(module = "AI 模型配置", action = "修改供应商", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody ProviderRequest request) {
        return R.ok(providerService.update(request));
    }

    @Operation(summary = "删除供应商（连同模型）")
    @SaCheckPermission("ai:provider:delete")
    @OperLog(module = "AI 模型配置", action = "删除供应商", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(providerService.remove(id));
    }

    @Operation(summary = "供应商下的模型列表")
    @SaCheckPermission("ai:provider:list")
    @GetMapping("/{id}/models")
    public R<List<AiModel>> models(@PathVariable long id) {
        return R.ok(providerService.models(id));
    }

    @Operation(summary = "新增模型")
    @SaCheckPermission("ai:provider:update")
    @OperLog(module = "AI 模型配置", action = "新增模型", type = OperType.CREATE)
    @PostMapping("/{id}/models")
    public R<Boolean> createModel(@PathVariable long id, @Valid @RequestBody ModelRequest request) {
        return R.ok(providerService.createModel(id, request));
    }

    @Operation(summary = "修改模型")
    @SaCheckPermission("ai:provider:update")
    @OperLog(module = "AI 模型配置", action = "修改模型", type = OperType.UPDATE)
    @PutMapping("/{id}/models")
    public R<Boolean> updateModel(@PathVariable long id, @Valid @RequestBody ModelRequest request) {
        return R.ok(providerService.updateModel(id, request));
    }

    @Operation(summary = "删除模型")
    @SaCheckPermission("ai:provider:update")
    @OperLog(module = "AI 模型配置", action = "删除模型", type = OperType.DELETE)
    @DeleteMapping("/{id}/models/{modelId}")
    public R<Boolean> removeModel(@PathVariable long id, @PathVariable long modelId) {
        return R.ok(providerService.removeModel(id, modelId));
    }

    @Operation(summary = "测试供应商连接")
    @SaCheckPermission("ai:provider:test")
    @OperLog(module = "AI 模型配置", action = "测试供应商连接", type = OperType.OTHER)
    @PostMapping("/{id}/test")
    public R<ProviderTestVO> test(@PathVariable long id) {
        return R.ok(providerService.test(id));
    }
}
