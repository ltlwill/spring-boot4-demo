package com.fourdspace.admin.service.system.role;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
import com.fourdspace.admin.dto.system.role.RoleExcelRow;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysRoleService {
    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysMenuMapper menuMapper;

    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("[a-z][a-z0-9:_-]{0,63}");
    private static final int MAX_ROLE_NAME_LENGTH = 64;
    private static final int MAX_ROLE_NAME_EN_LENGTH = 64;
    private static final int MAX_REMARK_LENGTH = 255;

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

    public byte[] exportRoles(String name, String code, Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BusinessException("状态参数不正确");
        }
        LambdaQueryWrapper<SysRole> query = Wrappers.<SysRole>lambdaQuery()
                .and(StrUtil.isNotBlank(name), q -> q
                        .like(SysRole::getRoleName, StrUtil.trim(name))
                        .or()
                        .like(SysRole::getRoleNameEn, StrUtil.trim(name)))
                .like(StrUtil.isNotBlank(code), SysRole::getRoleCode, StrUtil.trim(code))
                .eq(status != null, SysRole::getStatus, status);
        Long count = roleMapper.selectCount(query);
        if (count != null && count > ExcelSupport.MAX_EXPORT_ROWS) {
            throw new BusinessException("导出数据超过 " + ExcelSupport.MAX_EXPORT_ROWS + " 行，请缩小筛选范围后重试");
        }
        query.orderByAsc(SysRole::getSortOrder).orderByAsc(SysRole::getId);
        List<RoleExcelRow> rows = roleMapper.selectList(query).stream()
                .map(this::toRoleExportRow)
                .toList();
        return ExcelSupport.write(rows, RoleExcelRow.class, ExcelConstants.SHEET_ROLE);
    }

    public byte[] roleImportTemplate() {
        return ExcelSupport.write(List.of(), RoleExcelRow.class, ExcelConstants.SHEET_ROLE);
    }

    @Transactional(rollbackFor = Exception.class)
    public ExcelImportResult importRoles(MultipartFile file) {
        lockAndCheck(ExcelConstants.PERMISSION_ROLE_IMPORT);
        byte[] content = ExcelSupport.readImportBytes(file);
        List<ExcelSupport.SheetRow<RoleExcelRow>> rows = ExcelSupport.readSheetByIndex(
                content, RoleExcelRow.class, 0, ExcelSupport.MAX_IMPORT_ROWS);
        if (rows.isEmpty()) {
            throw new BusinessException("导入文件没有可导入的数据");
        }

        Map<String, SysRole> existingByCode = new HashMap<>();
        for (SysRole role : roleMapper.selectList(null)) {
            if (role.getRoleCode() != null) {
                existingByCode.put(role.getRoleCode(), role);
            }
        }

        Set<String> seenCodes = new HashSet<>();
        List<ExcelImportResult.RowError> errors = new ArrayList<>();
        List<RoleImportPlan> plans = new ArrayList<>();
        for (ExcelSupport.SheetRow<RoleExcelRow> sheetRow : rows) {
            RoleExcelRow row = sheetRow.data();
            List<String> rowErrors = new ArrayList<>();

            String roleCode = StrUtil.trim(row.getRoleCode());
            SysRole existing = null;
            if (StrUtil.isBlank(roleCode)) {
                rowErrors.add("角色编码不能为空");
            } else if (!ROLE_CODE_PATTERN.matcher(roleCode).matches()) {
                rowErrors.add("角色编码须以小写字母开头，只能包含小写字母、数字、冒号、下划线和短横线，最长64位");
            } else {
                if (!seenCodes.add(roleCode)) {
                    rowErrors.add("角色编码在文件中重复：" + roleCode);
                }
                if ("admin".equals(roleCode)) {
                    rowErrors.add("admin 为内置角色，不允许通过导入修改");
                } else {
                    existing = existingByCode.get(roleCode);
                    if (existing != null) {
                        try {
                            checkManageable(existing);
                        } catch (BusinessException e) {
                            rowErrors.add(e.getMessage());
                        }
                    }
                }
            }

            String roleName = StrUtil.trim(row.getRoleName());
            if (StrUtil.isBlank(roleName)) {
                rowErrors.add("角色名称不能为空");
            } else if (roleName.length() > MAX_ROLE_NAME_LENGTH) {
                rowErrors.add("角色名称不能超过" + MAX_ROLE_NAME_LENGTH + "个字符");
            }

            String roleNameEn = StrUtil.trimToEmpty(row.getRoleNameEn());
            if (roleNameEn.length() > MAX_ROLE_NAME_EN_LENGTH) {
                rowErrors.add("英文名称不能超过" + MAX_ROLE_NAME_EN_LENGTH + "个字符");
            }

            String remark = StrUtil.trimToEmpty(row.getRemark());
            if (remark.length() > MAX_REMARK_LENGTH) {
                rowErrors.add("备注不能超过" + MAX_REMARK_LENGTH + "个字符");
            }

            Integer status = ExcelSupport.parseStatus(row.getStatus(), rowErrors);
            Integer sortOrder = ExcelSupport.parseSortOrder(row.getSortOrder(), rowErrors);

            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(sheetRow.rowNumber(), String.join("；", rowErrors)));
                continue;
            }
            plans.add(new RoleImportPlan(existing, roleName, roleNameEn, roleCode, status, sortOrder, remark));
        }

        if (!errors.isEmpty()) {
            return ExcelImportResult.failed(rows.size(), errors);
        }

        for (RoleImportPlan plan : plans) {
            if (plan.existing() == null) {
                SysRole role = new SysRole();
                role.setRoleName(plan.roleName());
                role.setRoleNameEn(plan.roleNameEn());
                role.setRoleCode(plan.roleCode());
                role.setStatus(plan.status());
                role.setSortOrder(plan.sortOrder());
                role.setRemark(plan.remark());
                role.setVersion(0);
                try {
                    if (roleMapper.insert(role) != 1) {
                        throw new BusinessException("导入角色失败，请稍后重试");
                    }
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("角色编码已存在");
                }
            } else {
                SysRole existing = plan.existing();
                SysRole role = new SysRole();
                role.setId(existing.getId());
                role.setVersion(existing.getVersion());
                role.setRoleName(plan.roleName());
                role.setRoleNameEn(plan.roleNameEn());
                role.setRoleCode(plan.roleCode());
                role.setStatus(plan.status());
                role.setSortOrder(plan.sortOrder());
                role.setRemark(plan.remark());
                try {
                    checkChanged(roleMapper.updateById(role));
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("角色编码已存在");
                }
            }
        }
        return ExcelImportResult.success(rows.size());
    }

    private RoleExcelRow toRoleExportRow(SysRole role) {
        return new RoleExcelRow(
                ExcelSupport.escapeFormula(role.getRoleName()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(role.getRoleNameEn())),
                ExcelSupport.escapeFormula(role.getRoleCode()),
                role.getStatus() != null && role.getStatus() == 1
                        ? ExcelConstants.TEXT_ENABLED : ExcelConstants.TEXT_DISABLED,
                role.getSortOrder() == null ? "0" : String.valueOf(role.getSortOrder()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(role.getRemark())));
    }

    private record RoleImportPlan(SysRole existing, String roleName, String roleNameEn, String roleCode,
                                  Integer status, Integer sortOrder, String remark) {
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
