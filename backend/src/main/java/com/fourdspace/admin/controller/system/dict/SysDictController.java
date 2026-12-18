package com.fourdspace.admin.controller.system.dict;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.fourdspace.admin.dto.system.dict.DictItemRequest;
import com.fourdspace.admin.dto.system.dict.DictOptionVO;
import com.fourdspace.admin.dto.system.dict.DictTypeRequest;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
import com.fourdspace.admin.entity.system.dict.SysDictItem;
import com.fourdspace.admin.entity.system.dict.SysDictType;
import com.fourdspace.admin.service.system.dict.SysDictService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@SaCheckLogin
@Tag(name = "数据字典", description = "字典类型与字典项管理，以及业务下拉数据读取")
@RestController
@RequestMapping("/dicts")
@RequiredArgsConstructor
public class SysDictController {
    private final SysDictService dictService;

    @Operation(summary = "分页查询字典类型")
    @SaCheckPermission("dict:list")
    @GetMapping("/page")
    public R<IPage<SysDictType>> page(@RequestParam(defaultValue = "1") long current,
                                      @RequestParam(defaultValue = "10") long size,
                                      @RequestParam(required = false) String dictName,
                                      @RequestParam(required = false) String dictCode,
                                      @RequestParam(required = false) Integer status) {
        return R.ok(dictService.page(current, size, dictName, dictCode, status));
    }

    @Operation(summary = "批量读取字典下拉数据", description = "仅需登录即可调用，供业务页面渲染下拉与标签")
    @GetMapping("/options")
    public R<Map<String, List<DictOptionVO>>> options(@RequestParam String codes) {
        return R.ok(dictService.options(codes));
    }

    @Operation(summary = "查询字典项列表")
    @SaCheckPermission("dict:list")
    @GetMapping("/{id}/items")
    public R<List<SysDictItem>> items(@PathVariable long id) {
        return R.ok(dictService.items(id));
    }

    @Operation(summary = "新增字典类型")
    @SaCheckPermission("dict:add")
    @OperLog(module = "数据字典", action = "新增字典类型", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody DictTypeRequest request) {
        return R.ok(dictService.createType(request));
    }

    @Operation(summary = "修改字典类型")
    @SaCheckPermission("dict:update")
    @OperLog(module = "数据字典", action = "修改字典类型", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody DictTypeRequest request) {
        return R.ok(dictService.updateType(request));
    }

    @Operation(summary = "删除字典类型（连同字典项）")
    @SaCheckPermission("dict:delete")
    @OperLog(module = "数据字典", action = "删除字典类型", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(dictService.removeType(id));
    }

    @Operation(summary = "新增字典项")
    @SaCheckPermission("dict:update")
    @OperLog(module = "数据字典", action = "新增字典项", type = OperType.CREATE)
    @PostMapping("/{id}/items")
    public R<Boolean> createItem(@PathVariable long id, @Valid @RequestBody DictItemRequest request) {
        return R.ok(dictService.createItem(id, request));
    }

    @Operation(summary = "修改字典项")
    @SaCheckPermission("dict:update")
    @OperLog(module = "数据字典", action = "修改字典项", type = OperType.UPDATE)
    @PutMapping("/{id}/items")
    public R<Boolean> updateItem(@PathVariable long id, @Valid @RequestBody DictItemRequest request) {
        return R.ok(dictService.updateItem(id, request));
    }

    @Operation(summary = "删除字典项")
    @SaCheckPermission("dict:update")
    @OperLog(module = "数据字典", action = "删除字典项", type = OperType.DELETE)
    @DeleteMapping("/{id}/items/{itemId}")
    public R<Boolean> removeItem(@PathVariable long id, @PathVariable long itemId) {
        return R.ok(dictService.removeItem(id, itemId));
    }

    @Operation(summary = "导出字典（字典类型与字典项双工作表）")
    @SaCheckPermission(ExcelConstants.PERMISSION_DICT_EXPORT)
    @OperLog(module = ExcelConstants.MODULE_DICT, action = ExcelConstants.ACTION_DICT_EXPORT, type = OperType.EXPORT)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String dictName,
                                         @RequestParam(required = false) String dictCode,
                                         @RequestParam(required = false) Integer status) {
        byte[] content = dictService.exportDicts(dictName, dictCode, status);
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_DICTS, false));
    }

    @Operation(summary = "下载字典导入模板")
    @SaCheckPermission(ExcelConstants.PERMISSION_DICT_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_DICT, action = ExcelConstants.ACTION_DICT_TEMPLATE, type = OperType.EXPORT)
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] content = dictService.dictImportTemplate();
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_DICTS, true));
    }

    @Operation(summary = "导入字典（字典类型与字典项双工作表）")
    @SaCheckPermission(ExcelConstants.PERMISSION_DICT_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_DICT, action = ExcelConstants.ACTION_DICT_IMPORT, type = OperType.IMPORT)
    @PostMapping("/import")
    public R<ExcelImportResult> importDicts(@RequestParam("file") MultipartFile file) {
        return R.ok(dictService.importDicts(file));
    }
}
