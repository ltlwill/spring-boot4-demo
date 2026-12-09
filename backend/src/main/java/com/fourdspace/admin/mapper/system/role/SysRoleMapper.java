package com.fourdspace.admin.mapper.system.role;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.system.role.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {
    Long lockAuthorization();
    List<String> selectRoleCodes(@Param("userId") long userId);
    List<Long> selectUserRoleIds(@Param("userId") long userId);
    long countBindings(@Param("roleId") long roleId);
    void deleteUserRoles(@Param("userId") long userId);
    void insertUserRoles(@Param("userId") long userId, @Param("roleIds") List<Long> roleIds);
}
