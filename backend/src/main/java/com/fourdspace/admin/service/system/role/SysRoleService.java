package com.fourdspace.admin.service.system.role;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.role.RoleMenusRequest;
import com.fourdspace.admin.dto.system.role.RoleRequest;
import com.fourdspace.admin.dto.system.user.UserRolesRequest;
import com.fourdspace.admin.entity.system.menu.SysMenu;
import com.fourdspace.admin.entity.system.role.SysRole;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.menu.SysMenuMapper;
import com.fourdspace.admin.mapper.system.role.SysRoleMapper;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysRoleService {
    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysMenuMapper menuMapper;

    public IPage<SysRole> page(long current, long size, String name, String code, Integer status) {
        if (current < 1 || size < 1 || size > 100 || (status != null && status != 0 && status != 1)) {
            throw new BusinessException("分页或状态参数不正确");
        }
        return roleMapper.selectPage(new Page<>(current, size), Wrappers.<SysRole>lambdaQuery()
                .and(StrUtil.isNotBlank(name), q -> q
                        .like(SysRole::getRoleName, StrUtil.trim(name))
                        .or()
                        .like(SysRole::getRoleNameEn, StrUtil.trim(name)))
                .like(StrUtil.isNotBlank(code), SysRole::getRoleCode, StrUtil.trim(code))
                .eq(status != null, SysRole::getStatus, status)
                .orderByAsc(SysRole::getSortOrder).orderByAsc(SysRole::getId));
    }

    public List<SysRole> options() {
        return roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()
                .orderByAsc(SysRole::getSortOrder).orderByAsc(SysRole::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean create(RoleRequest request) {
        lockAndCheck("role:add");
        if ("admin".equals(request.roleCode())) {
            throw new BusinessException("admin 为保留角色编码");
        }
        SysRole role = fromRequest(request);
        role.setVersion(0);
        try {
            return roleMapper.insert(role) == 1;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("角色编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean update(RoleRequest request) {
        lockAndCheck("role:update");
        if (request.id() == null) {
            throw new BusinessException("角色 ID 不能为空");
        }
        SysRole existing = requireRole(request.id());
        checkMutable(existing);
        checkManageable(existing);
        checkVersion(existing.getVersion(), request.version());
        if ("admin".equals(request.roleCode())) {
            throw new BusinessException("admin 为保留角色编码");
        }
        SysRole role = fromRequest(request);
        role.setId(existing.getId());
        role.setVersion(existing.getVersion());
        try {
            checkChanged(roleMapper.updateById(role));
        } catch (DuplicateKeyException e) {
            throw new BusinessException("角色编码已存在");
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean remove(long id) {
        lockAndCheck("role:delete");
        SysRole role = requireRole(id);
        checkMutable(role);
        checkManageable(role);
        if (roleMapper.countBindings(id) > 0) {
            throw new BusinessException("该角色已分配给用户，请先解除绑定");
        }
        menuMapper.deleteRoleMenus(id);
        checkChanged(roleMapper.deleteById(id));
        return true;
    }

    @Transactional(readOnly = true)
    public RoleMenusRequest roleMenus(long id) {
        SysRole role = requireRole(id);
        return new RoleMenusRequest(menuMapper.selectMenuIdsByRole(id), role.getVersion());
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean grantMenus(long id, RoleMenusRequest request) {
        lockAndCheck("role:grant");
        SysRole role = requireRole(id);
        checkMutable(role);
        checkManageable(role);
        checkVersion(role.getVersion(), request.version());
        List<Long> menuIds = normalizeMenus(request.menuIds());
        checkGrantableMenus(menuIds);
        menuMapper.deleteRoleMenus(id);
        if (!menuIds.isEmpty()) {
            menuMapper.insertRoleMenus(id, menuIds);
        }
        SysRole changed = new SysRole();
        changed.setId(id);
        changed.setVersion(role.getVersion());
        checkChanged(roleMapper.updateById(changed));
        return true;
    }

    @Transactional(readOnly = true)
    public UserRolesRequest userRoles(long userId) {
        SysUser user = requireUser(userId);
        return new UserRolesRequest(roleMapper.selectUserRoleIds(userId), user.getVersion());
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean assign(long userId, UserRolesRequest request) {
        lockAndCheck("user:assign-role");
        SysUser user = userMapper.lockById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        checkVersion(user.getVersion(), request.version());
        checkManageableUser(userId);
        List<Long> existingIds = roleMapper.selectUserRoleIds(userId);
        List<Long> requestedIds = List.copyOf(new LinkedHashSet<>(request.roleIds()));
        boolean keepsAdmin = false;
        for (Long roleId : requestedIds) {
            SysRole role = requireRole(roleId);
            if (role.getStatus() != 1 && !existingIds.contains(roleId)) {
                throw new BusinessException("不能分配已禁用的角色");
            }
            checkManageable(role);
            keepsAdmin |= "admin".equals(role.getRoleCode());
        }
        if (userId == 1L && !keepsAdmin) {
            throw new BusinessException("不能解除内置管理员的超级管理员角色");
        }
        roleMapper.deleteUserRoles(userId);
        if (!requestedIds.isEmpty()) {
            roleMapper.insertUserRoles(userId, requestedIds);
        }
        SysUser changed = new SysUser();
        changed.setId(userId);
        changed.setVersion(user.getVersion());
        checkChanged(userMapper.updateById(changed));
        return true;
    }

    // 所有权限写入共用同一行锁，避免并发授权绕过范围检查或产生孤立绑定。
    public void lockAndCheck(String permission) {
        if (roleMapper.lockAuthorization() == null) {
            throw new BusinessException("请先初始化角色管理数据");
        }
        if (!StpUtil.getPermissionList().contains(permission)) {
            throw new BusinessException(403, "当前权限已变更，请刷新后重试");
        }
    }

    public void checkManageableUser(long userId) {
        if (isAdmin()) {
            return;
        }
        if (userId == 1L) {
            throw new BusinessException(403, "无权修改内置管理员");
        }
        for (Long roleId : roleMapper.selectUserRoleIds(userId)) {
            checkManageable(requireRole(roleId));
        }
    }

    private boolean isAdmin() {
        return roleMapper.selectRoleCodes(StpUtil.getLoginIdAsLong()).contains("admin");
    }

    private void checkManageable(SysRole role) {
        if (isAdmin()) {
            return;
        }
        if ("admin".equals(role.getRoleCode())) {
            throw new BusinessException(403, "只有超级管理员可以分配或管理超级管理员角色");
        }
        checkGrantable(menuMapper.selectRoleMenuPermissions(role.getId()));
    }

    private void checkGrantable(List<String> permissions) {
        if (!isAdmin() && !StpUtil.getPermissionList().containsAll(permissions)) {
            throw new BusinessException(403, "不能管理或授予超出自身范围的权限");
        }
    }

    private void checkGrantableMenus(List<Long> menuIds) {
        if (isAdmin() || menuIds.isEmpty()) {
            return;
        }
        List<String> required = menuMapper.selectBatchIds(menuIds).stream()
                .map(SysMenu::getPermission)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (!StpUtil.getPermissionList().containsAll(required)) {
            throw new BusinessException(403, "不能管理或授予超出自身范围的权限");
        }
    }

    // 授权按钮时自动补齐上级菜单，保证侧边栏能渲染出完整层级。
    private List<Long> normalizeMenus(List<Long> requested) {
        if (requested.isEmpty()) {
            return List.of();
        }
        Map<Long, SysMenu> all = menuMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysMenu::getId, menu -> menu));
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long id : requested) {
            SysMenu menu = all.get(id);
            if (menu == null) {
                throw new BusinessException("存在无效的菜单，请刷新后重试");
            }
            result.add(id);
            SysMenu cursor = menu;
            for (int guard = 0; cursor.getParentId() != null && cursor.getParentId() != 0 && guard < 64; guard++) {
                if (!result.add(cursor.getParentId())) {
                    break;
                }
                cursor = all.get(cursor.getParentId());
                if (cursor == null) {
                    throw new BusinessException("菜单层级不完整，请刷新后重试");
                }
            }
        }
        return List.copyOf(result);
    }

    private void checkMutable(SysRole role) {
        if ("admin".equals(role.getRoleCode())) {
            throw new BusinessException("内置超级管理员角色不能修改、禁用或删除");
        }
    }

    private SysRole requireRole(long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException("角色不存在或已删除");
        }
        return role;
    }

    private SysUser requireUser(long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        return user;
    }

    private SysRole fromRequest(RoleRequest request) {
        SysRole role = new SysRole();
        role.setRoleName(request.roleName().trim());
        role.setRoleNameEn(StrUtil.trimToEmpty(request.roleNameEn()));
        role.setRoleCode(request.roleCode());
        role.setStatus(request.status());
        role.setSortOrder(request.sortOrder());
        role.setRemark(StrUtil.trimToEmpty(request.remark()));
        return role;
    }

    private void checkVersion(Integer actual, Integer expected) {
        if (expected == null || !Objects.equals(actual, expected)) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }

    private void checkChanged(int count) {
        if (count != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }
}
