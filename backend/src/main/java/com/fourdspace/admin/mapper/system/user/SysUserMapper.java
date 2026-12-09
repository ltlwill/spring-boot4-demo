package com.fourdspace.admin.mapper.system.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.system.user.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 系统用户 Mapper。
 *
 * <p>继承 MyBatis-Plus {@link BaseMapper} 获得单表 CRUD 能力；
 * 自定义 SQL 写在 resources/mapper/system/user/SysUserMapper.xml 中。</p>
 *
 * @author 4dspace
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * 根据用户名查询用户（自定义 SQL，对应 SysUserMapper.xml 中的 selectByUsername）。
     *
     * @param username 用户名
     * @return 用户对象，不存在返回 null
     */
    SysUser selectByUsername(@Param("username") String username);

    SysUser lockById(@Param("id") long id);
}
