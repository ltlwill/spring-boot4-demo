package com.fourdspace.admin.mapper.system.menu;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.system.menu.SysMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {
    List<String> selectPermissionsByUser(@Param("userId") long userId);

    List<String> selectAllPermissions();

    List<SysMenu> selectMenusByUser(@Param("userId") long userId);

    List<SysMenu> selectPublicMenusByUser(@Param("userId") long userId);

    List<Long> selectMenuIdsByRole(@Param("roleId") long roleId);

    List<String> selectRoleMenuPermissions(@Param("roleId") long roleId);

    void deleteRoleMenus(@Param("roleId") long roleId);

    void insertRoleMenus(@Param("roleId") long roleId, @Param("menuIds") List<Long> menuIds);
}
