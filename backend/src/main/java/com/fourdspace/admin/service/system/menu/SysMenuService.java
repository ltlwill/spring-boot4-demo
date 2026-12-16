package com.fourdspace.admin.service.system.menu;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.menu.MenuRequest;
import com.fourdspace.admin.entity.system.menu.SysMenu;
import com.fourdspace.admin.mapper.system.menu.SysMenuMapper;
import com.fourdspace.admin.mapper.system.role.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysMenuService {
    private static final Pattern ROUTE_PATTERN = Pattern.compile("^[a-z][a-z0-9-]*(/[a-z][a-z0-9-]*)*$");
    private static final Pattern EXTERNAL_URL_PATTERN = Pattern.compile("^https?://\\S+$");
    private static final Pattern PERMISSION_PATTERN = Pattern.compile("^[a-z][a-z0-9-]*(:[a-z][a-z0-9-]*)+$");
    private static final Pattern I18N_PATTERN = Pattern.compile("^[a-z][a-zA-Z0-9._-]{0,63}$");
    private static final Pattern ICON_PATTERN = Pattern.compile("^[a-z][a-z0-9-]{0,31}$");
    private static final long SYSTEM_MENU_ROOT_ID = 2L;
    private static final String SYSTEM_MENU_KEY = "menu.system";
    private static final String SYSTEM_ROUTE_PREFIX = "system/";

    private final SysMenuMapper menuMapper;
    private final SysRoleMapper roleMapper;

    public List<SysMenu> tree() {
        return buildTree(menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                .orderByAsc(SysMenu::getSortOrder).orderByAsc(SysMenu::getId)));
    }

    public List<SysMenu> grantTree() {
        return buildTree(menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getStatus, 1)
                .orderByAsc(SysMenu::getSortOrder).orderByAsc(SysMenu::getId)));
    }

    public List<SysMenu> userMenus(long userId) {
        if (isAdmin(userId)) {
            return buildTree(menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                    .in(SysMenu::getMenuType, 1, 2, 4)
                    .and(wrapper -> wrapper.eq(SysMenu::getStatus, 1).or().eq(SysMenu::getBuiltin, 1))
                    .orderByAsc(SysMenu::getSortOrder).orderByAsc(SysMenu::getId)));
        }
        return buildTree(userVisibleMenus(userId));
    }

    private List<SysMenu> userVisibleMenus(long userId) {
        List<SysMenu> granted = menuMapper.selectMenusByUser(userId);
        List<SysMenu> publicMenus = menuMapper.selectPublicMenusByUser(userId);
        if (publicMenus.isEmpty()) {
            return granted;
        }
        Map<Long, SysMenu> merged = new LinkedHashMap<>();
        for (SysMenu menu : granted) {
            merged.put(menu.getId(), menu);
        }
        Map<Long, SysMenu> directories = null;
        for (SysMenu menu : publicMenus) {
            merged.putIfAbsent(menu.getId(), menu);
            Long parentId = menu.getParentId();
            if (parentId == null || parentId == 0) {
                continue;
            }
            if (directories == null) {
                directories = new LinkedHashMap<>();
                for (SysMenu directory : menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                        .eq(SysMenu::getStatus, 1)
                        .eq(SysMenu::getMenuType, 1))) {
                    directories.put(directory.getId(), directory);
                }
            }
            for (int guard = 0; parentId != null && parentId > 0 && guard < 64; guard++) {
                SysMenu directory = directories.get(parentId);
                if (directory == null) {
                    break;
                }
                merged.putIfAbsent(directory.getId(), directory);
                parentId = directory.getParentId();
            }
        }
        List<SysMenu> result = new ArrayList<>(merged.values());
        result.sort(Comparator
                .comparing(SysMenu::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysMenu::getId, Comparator.nullsLast(Long::compareTo)));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean create(MenuRequest request) {
        SysMenu menu = new SysMenu();
        apply(request, menu, null);
        menu.setBuiltin(0);
        try {
            return menuMapper.insert(menu) == 1;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("路由路径或权限码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean update(MenuRequest request) {
        if (request.id() == null) {
            throw new BusinessException("菜单 ID 不能为空");
        }
        SysMenu existing = requireMenu(request.id());
        SysMenu menu = new SysMenu();
        apply(request, menu, existing);
        try {
            int changed = menuMapper.update(null, Wrappers.<SysMenu>lambdaUpdate()
                    .eq(SysMenu::getId, existing.getId())
                    .set(SysMenu::getParentId, menu.getParentId())
                    .set(SysMenu::getMenuName, menu.getMenuName())
                    .set(SysMenu::getMenuNameEn, menu.getMenuNameEn())
                    .set(SysMenu::getI18nKey, menu.getI18nKey())
                    .set(SysMenu::getMenuType, menu.getMenuType())
                    .set(SysMenu::getRoutePath, menu.getRoutePath())
                    .set(SysMenu::getPermission, menu.getPermission())
                    .set(SysMenu::getIcon, menu.getIcon())
                    .set(SysMenu::getSortOrder, menu.getSortOrder())
                    .set(SysMenu::getVisible, menu.getVisible())
                    .set(SysMenu::getStatus, menu.getStatus())
                    .set(SysMenu::getIsPublic, menu.getIsPublic())
                    .set(SysMenu::getUpdateTime, LocalDateTime.now()));
            checkChanged(changed);
            return true;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("路由路径或权限码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean remove(long id) {
        SysMenu existing = requireMenu(id);
        if (Objects.equals(existing.getBuiltin(), 1)) {
            throw new BusinessException("内置菜单不能删除");
        }
        long children = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getParentId, id));
        if (children > 0) {
            throw new BusinessException("请先删除下级菜单");
        }
        return menuMapper.deleteById(id) == 1;
    }

    public SysMenu requireMenu(long id) {
        SysMenu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw new BusinessException("菜单不存在或已删除");
        }
        return menu;
    }

    private void apply(MenuRequest request, SysMenu menu, SysMenu existing) {
        long parentId = request.parentId();
        int type = request.menuType();
        SysMenu parent = parentId == 0 ? null : requireMenu(parentId);
        if (existing != null && parentId != 0
                && (parentId == existing.getId() || isDescendant(existing.getId(), parentId))) {
            throw new BusinessException("上级菜单不能选择自身或其下级");
        }
        if (type == 3) {
            if (parent == null || parent.getMenuType() != 2) {
                throw new BusinessException("按钮必须挂在菜单下");
            }
        } else if (type == 2) {
            if (parent != null && parent.getMenuType() != 1) {
                throw new BusinessException("菜单只能挂在目录或根节点下");
            }
        } else if (parent != null && parent.getMenuType() != 1) {
            throw new BusinessException("目录只能挂在目录或根节点下");
        }

        menu.setParentId(parentId);
        menu.setMenuName(request.menuName().trim());
        menu.setMenuNameEn(blankToNull(request.menuNameEn()));
        menu.setI18nKey(blankToNull(request.i18nKey()));
        menu.setMenuType(type);
        menu.setRoutePath(blankToNull(request.routePath()));
        menu.setPermission(blankToNull(request.permission()));
        menu.setIcon(blankToNull(request.icon()));
        menu.setSortOrder(request.sortOrder());
        menu.setVisible(request.visible());
        menu.setStatus(request.status());
        int publicFlag = request.isPublic() != null
                ? request.isPublic()
                : existing == null || existing.getIsPublic() == null ? 0 : existing.getIsPublic();
        if (publicFlag != 0 && publicFlag != 1) {
            throw new BusinessException("访问方式不正确");
        }
        if (publicFlag == 1 && type != 2 && type != 4) {
            throw new BusinessException("仅页面菜单和外链菜单可设为登录可见");
        }
        if (publicFlag == 1 && (isSystemRoute(menu.getRoutePath())
                || (parent != null && isSystemManaged(parent.getId())))) {
            throw new BusinessException("系统管理下的菜单不能设为登录可见");
        }
        menu.setIsPublic(publicFlag);

        if (menu.getRoutePath() != null) {
            if (type == 4) {
                if (menu.getRoutePath().length() > 255
                        || !EXTERNAL_URL_PATTERN.matcher(menu.getRoutePath()).matches()) {
                    throw new BusinessException("外链地址必须是以 http:// 或 https:// 开头的有效地址");
                }
            } else {
                if (type != 2) {
                    throw new BusinessException("仅页面菜单支持路由路径");
                }
                if (!ROUTE_PATTERN.matcher(menu.getRoutePath()).matches()) {
                    throw new BusinessException("路由路径格式不正确");
                }
            }
            ensureUniqueRoute(menu.getRoutePath(), existing);
        } else if (type == 2) {
            throw new BusinessException("菜单必须配置路由路径");
        } else if (type == 4) {
            throw new BusinessException("外链菜单必须配置外链地址");
        }
        if (menu.getPermission() != null) {
            if (type == 1) {
                throw new BusinessException("目录不能配置权限码");
            }
            if (!PERMISSION_PATTERN.matcher(menu.getPermission()).matches()) {
                throw new BusinessException("权限码格式不正确");
            }
            ensureUniquePermission(menu.getPermission(), existing);
        } else if (type == 3) {
            throw new BusinessException("按钮必须配置权限码");
        }
        if (menu.getI18nKey() != null && !I18N_PATTERN.matcher(menu.getI18nKey()).matches()) {
            throw new BusinessException("国际化键格式不正确");
        }
        if (menu.getIcon() != null && !ICON_PATTERN.matcher(menu.getIcon()).matches()) {
            throw new BusinessException("图标标识格式不正确");
        }
        ensureUniqueName(menu.getMenuName(), parentId, existing);
        if (existing != null) {
            checkBuiltinPinned(existing, menu);
            checkChildrenCompatible(existing, type);
        }
    }

    private void checkBuiltinPinned(SysMenu existing, SysMenu menu) {
        if (!Objects.equals(existing.getBuiltin(), 1)) {
            return;
        }
        if (!Objects.equals(existing.getParentId(), menu.getParentId())
                || !Objects.equals(existing.getMenuType(), menu.getMenuType())
                || !Objects.equals(existing.getRoutePath(), menu.getRoutePath())
                || !Objects.equals(existing.getPermission(), menu.getPermission())) {
            throw new BusinessException("内置菜单不能修改层级、类型、路由或权限码");
        }
    }

    private void checkChildrenCompatible(SysMenu existing, int newType) {
        if (Objects.equals(existing.getMenuType(), newType)) {
            return;
        }
        List<SysMenu> children = menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getParentId, existing.getId()));
        if (children.isEmpty()) {
            return;
        }
        if (newType == 3) {
            throw new BusinessException("存在下级节点，不能改为按钮");
        }
        if (newType == 4) {
            throw new BusinessException("存在下级节点，不能改为外链菜单");
        }
        boolean compatible = children.stream().allMatch(child -> newType == 1
                ? !Objects.equals(child.getMenuType(), 3)
                : Objects.equals(child.getMenuType(), 3));
        if (!compatible) {
            throw new BusinessException("下级节点类型与目标类型不兼容");
        }
    }

    private boolean isSystemManaged(long menuId) {
        long current = menuId;
        for (int guard = 0; current > 0 && guard < 64; guard++) {
            SysMenu node = menuMapper.selectById(current);
            if (node == null) {
                return false;
            }
            if (Objects.equals(node.getId(), SYSTEM_MENU_ROOT_ID)
                    || SYSTEM_MENU_KEY.equals(node.getI18nKey())
                    || isSystemRoute(node.getRoutePath())) {
                return true;
            }
            current = node.getParentId() == null ? 0 : node.getParentId();
        }
        return false;
    }

    private static boolean isSystemRoute(String routePath) {
        return routePath != null
                && (routePath.equals("system") || routePath.startsWith(SYSTEM_ROUTE_PREFIX));
    }

    private boolean isDescendant(long ancestorId, long nodeId) {
        long current = nodeId;
        for (int guard = 0; current > 0 && guard < 64; guard++) {
            SysMenu node = menuMapper.selectById(current);
            if (node == null) {
                return false;
            }
            if (Objects.equals(node.getParentId(), ancestorId)) {
                return true;
            }
            current = node.getParentId() == null ? 0 : node.getParentId();
        }
        return false;
    }

    private void ensureUniqueName(String name, long parentId, SysMenu existing) {
        Long count = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getParentId, parentId)
                .eq(SysMenu::getMenuName, name)
                .ne(existing != null, SysMenu::getId, existing == null ? null : existing.getId()));
        if (count > 0) {
            throw new BusinessException("同级下已存在同名菜单");
        }
    }

    private void ensureUniqueRoute(String routePath, SysMenu existing) {
        Long count = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getRoutePath, routePath)
                .ne(existing != null, SysMenu::getId, existing == null ? null : existing.getId()));
        if (count > 0) {
            throw new BusinessException("路由路径已存在");
        }
    }

    private void ensureUniquePermission(String permission, SysMenu existing) {
        Long count = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getPermission, permission)
                .ne(existing != null, SysMenu::getId, existing == null ? null : existing.getId()));
        if (count > 0) {
            throw new BusinessException("权限码已存在");
        }
    }

    private boolean isAdmin(long userId) {
        return roleMapper.selectRoleCodes(userId).contains("admin");
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void checkChanged(int count) {
        if (count != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }

    private List<SysMenu> buildTree(List<SysMenu> menus) {
        Map<Long, SysMenu> index = new LinkedHashMap<>();
        for (SysMenu menu : menus) {
            menu.setChildren(null);
            index.put(menu.getId(), menu);
        }
        List<SysMenu> roots = new ArrayList<>();
        for (SysMenu menu : menus) {
            Long parentId = menu.getParentId() == null ? 0L : menu.getParentId();
            SysMenu parent = parentId == 0 ? null : index.get(parentId);
            if (parent == null) {
                roots.add(menu);
            } else {
                if (parent.getChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(menu);
            }
        }
        return roots;
    }
}
