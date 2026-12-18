package com.fourdspace.admin.controller.system.role;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
import com.fourdspace.admin.dto.system.role.RoleMenusRequest;
import com.fourdspace.admin.dto.system.role.RoleRequest;
import com.fourdspace.admin.entity.system.role.SysRole;
import com.fourdspace.admin.service.system.role.SysRoleService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@SaCheckLogin
@Tag(name = "角色管理")
@RestController
@RequestMapping("/roles")
@RequiredArgsConstructor
public class SysRoleController {
    private final SysRoleService roleService;

    @SaCheckPermission("role:list")
    @GetMapping("/page")
    public R<IPage<SysRole>> page(@RequestParam(defaultValue = "1") long current,
                                  @RequestParam(defaultValue = "10") long size,
                                  @RequestParam(required = false) String roleName,
                                  @RequestParam(required = false) String roleCode,
                                  @RequestParam(required = false) Integer status) {
        return R.ok(roleService.page(current, size, roleName, roleCode, status));
    }

    @SaCheckPermission(value = {"role:list", "user:assign-role"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<SysRole>> options() {
        return R.ok(roleService.options());
    }

    @SaCheckPermission("role:add")
    @OperLog(module = "角色管理", action = "新增角色", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody RoleRequest request) {
        return R.ok(roleService.create(request));
    }

    @SaCheckPermission("role:update")
    @OperLog(module = "角色管理", action = "修改角色", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody RoleRequest request) {
        return R.ok(roleService.update(request));
    }

    @SaCheckPermission("role:delete")
    @OperLog(module = "角色管理", action = "删除角色", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(roleService.remove(id));
    }

    @SaCheckPermission("role:grant")
    @GetMapping("/{id}/menus")
    public R<RoleMenusRequest> menus(@PathVariable long id) {
        return R.ok(roleService.roleMenus(id));
    }

    @SaCheckPermission("role:grant")
    @OperLog(module = "角色管理", action = "角色授权", type = OperType.GRANT)
    @PutMapping("/{id}/menus")
    public R<Boolean> grantMenus(@PathVariable long id, @Valid @RequestBody RoleMenusRequest request) {
        return R.ok(roleService.grantMenus(id, request));
    }

    @SaCheckPermission(ExcelConstants.PERMISSION_ROLE_EXPORT)
    @OperLog(module = ExcelConstants.MODULE_ROLE, action = ExcelConstants.ACTION_ROLE_EXPORT, type = OperType.EXPORT)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String roleName,
                                         @RequestParam(required = false) String roleCode,
                                         @RequestParam(required = false) Integer status) {
        byte[] content = roleService.exportRoles(roleName, roleCode, status);
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_ROLES, false));
    }

    @SaCheckPermission(ExcelConstants.PERMISSION_ROLE_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_ROLE, action = ExcelConstants.ACTION_ROLE_TEMPLATE, type = OperType.EXPORT)
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] content = roleService.roleImportTemplate();
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_ROLES, true));
    }

    @SaCheckPermission(ExcelConstants.PERMISSION_ROLE_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_ROLE, action = ExcelConstants.ACTION_ROLE_IMPORT, type = OperType.IMPORT)
    @PostMapping("/import")
    public R<ExcelImportResult> importRoles(@RequestParam("file") MultipartFile file) {
        return R.ok(roleService.importRoles(file));
    }
}
