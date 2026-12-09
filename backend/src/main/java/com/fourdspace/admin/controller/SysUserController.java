package com.fourdspace.admin.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.entity.SysUser;
import com.fourdspace.admin.service.SysUserService;
import com.fourdspace.admin.service.SysRoleService;
import com.fourdspace.admin.dto.PasswordResetRequest;
import com.fourdspace.admin.dto.UserRequest;
import com.fourdspace.admin.dto.UserRolesRequest;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

    @Operation(summary = "分页查询用户列表", description = "支持按用户名、昵称模糊搜索，按状态过滤")
    @SaCheckPermission("user:list")
    @GetMapping("/page")
    public R<IPage<SysUser>> page(@RequestParam(defaultValue = "1") long current,
                                  @RequestParam(defaultValue = "10") long size,
                                  @RequestParam(required = false) String username,
                                  @RequestParam(required = false) String nickname,
                                  @RequestParam(required = false) Integer status) {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .like(StrUtil.isNotBlank(username), SysUser::getUsername, StrUtil.trim(username))
                .like(StrUtil.isNotBlank(nickname), SysUser::getNickname, StrUtil.trim(nickname))
                .eq(status != null, SysUser::getStatus, status)
                .orderByDesc(SysUser::getId);
        return R.ok(sysUserService.page(new Page<>(current, size), wrapper));
    }

    @Operation(summary = "根据 ID 查询用户")
    @SaCheckPermission("user:list")
    @GetMapping("/{id}")
    public R<SysUser> getById(@PathVariable Long id) {
        return R.ok(sysUserService.getById(id));
    }

    @Operation(summary = "新增用户")
    @SaCheckPermission("user:add")
    @PostMapping
    public R<Boolean> save(@Valid @RequestBody UserRequest request) {
        return R.ok(sysUserService.createManagedUser(request));
    }

    @Operation(summary = "修改用户")
    @SaCheckPermission("user:update")
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody UserRequest request) {
        return R.ok(sysUserService.updateManagedUser(request));
    }

    @Operation(summary = "根据 ID 删除用户（逻辑删除）")
    @SaCheckPermission("user:delete")
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable Long id) {
        return R.ok(sysUserService.removeManagedUser(id));
    }

    @Operation(summary = "重置用户密码")
    @SaCheckPermission("user:reset-password")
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
    @PutMapping("/{id}/roles")
    public R<Boolean> assignRoles(@PathVariable long id, @Valid @RequestBody UserRolesRequest request) {
        return R.ok(roleService.assign(id, request));
    }
}
