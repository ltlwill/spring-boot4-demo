package com.fourdspace.admin.controller.system.user;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.service.system.user.SysUserService;
import com.fourdspace.admin.service.system.role.SysRoleService;
import com.fourdspace.admin.dto.system.user.PasswordResetRequest;
import com.fourdspace.admin.dto.system.user.UserRequest;
import com.fourdspace.admin.dto.system.user.UserRolesRequest;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

/**
 * 系统用户管理接口（演示 MyBatis-Plus CRUD、分页与 Sa-Token 权限校验）。
 *
 * @author 4dspace
 */
@SaCheckLogin
@Tag(name = "用户管理", description = "用户的增删改查（演示多数据源与权限控制）")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class SysUserController {

    private final SysUserService sysUserService;
    private final SysRoleService roleService;

    @Operation(summary = "分页查询用户列表", description = "支持按用户名、昵称、手机号模糊搜索，按状态过滤")
    @SaCheckPermission("user:list")
    @GetMapping("/page")
    public R<IPage<SysUser>> page(@RequestParam(defaultValue = "1") long current,
                                  @RequestParam(defaultValue = "10") long size,
                                  @RequestParam(required = false) String username,
                                  @RequestParam(required = false) String nickname,
                                  @RequestParam(required = false) String phone,
                                  @RequestParam(required = false) Integer status,
                                  @RequestParam(required = false) Long deptId) {
        return R.ok(sysUserService.page(current, size, username, nickname, phone, status, deptId));
    }

    @Operation(summary = "根据 ID 查询用户")
    @SaCheckPermission("user:list")
    @GetMapping("/{id}")
    public R<SysUser> getById(@PathVariable Long id) {
        return R.ok(sysUserService.getById(id));
    }

    @Operation(summary = "新增用户")
    @SaCheckPermission("user:add")
    @OperLog(module = "用户管理", action = "新增用户", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> save(@Valid @RequestBody UserRequest request) {
        return R.ok(sysUserService.createManagedUser(request));
    }

    @Operation(summary = "修改用户")
    @SaCheckPermission("user:update")
    @OperLog(module = "用户管理", action = "修改用户", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody UserRequest request) {
        return R.ok(sysUserService.updateManagedUser(request));
    }

    @Operation(summary = "根据 ID 删除用户（逻辑删除）")
    @SaCheckPermission("user:delete")
    @OperLog(module = "用户管理", action = "删除用户", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable Long id) {
        return R.ok(sysUserService.removeManagedUser(id));
    }

    @Operation(summary = "重置用户密码")
    @SaCheckPermission("user:reset-password")
    @OperLog(module = "用户管理", action = "重置密码", type = OperType.UPDATE)
    @PutMapping("/{id}/password")
    public R<Boolean> resetPassword(@PathVariable long id, @Valid @RequestBody PasswordResetRequest request) {
        return R.ok(sysUserService.resetPassword(id, request.password()));
    }

    @Operation(summary = "查询用户的角色绑定")
    @SaCheckPermission("user:assign-role")
    @GetMapping("/{id}/roles")
    public R<UserRolesRequest> roles(@PathVariable long id) {
        return R.ok(roleService.userRoles(id));
    }

    @Operation(summary = "分配用户角色")
    @SaCheckPermission("user:assign-role")
    @OperLog(module = "用户管理", action = "分配用户角色", type = OperType.GRANT)
    @PutMapping("/{id}/roles")
    public R<Boolean> assignRoles(@PathVariable long id, @Valid @RequestBody UserRolesRequest request) {
        return R.ok(roleService.assign(id, request));
    }

    @Operation(summary = "导出用户")
    @SaCheckPermission(ExcelConstants.PERMISSION_USER_EXPORT)
    @OperLog(module = ExcelConstants.MODULE_USER, action = ExcelConstants.ACTION_USER_EXPORT, type = OperType.EXPORT)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String username,
                                         @RequestParam(required = false) String nickname,
                                         @RequestParam(required = false) String phone,
                                         @RequestParam(required = false) Integer status,
                                         @RequestParam(required = false) Long deptId) {
        byte[] content = sysUserService.exportUsers(username, nickname, phone, status, deptId);
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_USERS, false));
    }

    @Operation(summary = "下载用户导入模板")
    @SaCheckPermission(ExcelConstants.PERMISSION_USER_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_USER, action = ExcelConstants.ACTION_USER_TEMPLATE, type = OperType.EXPORT)
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] content = sysUserService.userImportTemplate();
        return ExcelSupport.attachment(content, ExcelSupport.fileName(ExcelConstants.FILE_PREFIX_USERS, true));
    }

    @Operation(summary = "导入用户")
    @SaCheckPermission(ExcelConstants.PERMISSION_USER_IMPORT)
    @OperLog(module = ExcelConstants.MODULE_USER, action = ExcelConstants.ACTION_USER_IMPORT, type = OperType.IMPORT)
    @PostMapping("/import")
    public R<ExcelImportResult> importUsers(@RequestParam("file") MultipartFile file) {
        return R.ok(sysUserService.importUsers(file));
    }
}
