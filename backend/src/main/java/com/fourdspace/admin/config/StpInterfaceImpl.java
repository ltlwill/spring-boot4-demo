package com.fourdspace.admin.config;

import cn.dev33.satoken.stp.StpInterface;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.mapper.system.menu.SysMenuMapper;
import com.fourdspace.admin.mapper.system.role.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        long userId = Long.parseLong(loginId.toString());
        if (roleMapper.selectRoleCodes(userId).contains("admin")) {
            return menuMapper.selectAllPermissions();
        }
        return menuMapper.selectPermissionsByUser(userId);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return roleMapper.selectRoleCodes(Long.parseLong(loginId.toString()));
    }
}
