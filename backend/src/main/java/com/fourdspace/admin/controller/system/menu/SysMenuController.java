package com.fourdspace.admin.controller.system.menu;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.system.menu.MenuRequest;
import com.fourdspace.admin.entity.system.menu.SysMenu;
import com.fourdspace.admin.service.system.menu.SysMenuService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@SaCheckLogin
@Tag(name = "菜单管理")
@RestController
@RequestMapping("/menus")
@RequiredArgsConstructor
public class SysMenuController {
    private final SysMenuService menuService;

    @SaCheckPermission("menu:list")
    @GetMapping("/tree")
    public R<List<SysMenu>> tree() {
        return R.ok(menuService.tree());
    }

    @SaCheckPermission("role:grant")
    @GetMapping("/grant-tree")
    public R<List<SysMenu>> grantTree() {
        return R.ok(menuService.grantTree());
    }

    @SaCheckPermission("menu:add")
    @OperLog(module = "菜单管理", action = "新增菜单", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody MenuRequest request) {
        return R.ok(menuService.create(request));
    }

    @SaCheckPermission("menu:update")
    @OperLog(module = "菜单管理", action = "修改菜单", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody MenuRequest request) {
        return R.ok(menuService.update(request));
    }

    @SaCheckPermission("menu:delete")
    @OperLog(module = "菜单管理", action = "删除菜单", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(menuService.remove(id));
    }
}
