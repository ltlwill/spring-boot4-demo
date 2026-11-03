package com.example.demo.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.demo.entity.SysUser;

/**
 * 系统用户业务接口。
 *
 * @author example
 */
public interface SysUserService extends IService<SysUser> {

    /**
     * 根据用户名查询用户。
     *
     * @param username 用户名
     * @return 用户对象，不存在返回 null
     */
    SysUser getByUsername(String username);
}
