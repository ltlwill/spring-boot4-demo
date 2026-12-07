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

    /**
     * 根据企业微信成员 UserId 查询用户。
     *
     * @param wecomUserId 企业微信成员 UserId
     * @return 用户对象，不存在返回 null
     */
    SysUser getByWecomUserId(String wecomUserId);

    /**
     * 查询企业微信绑定的本地用户，不存在时自动创建。
     *
     * @param wecomUserId 企业微信成员 UserId
     * @param nickname    企业微信成员名称
     * @return 本地用户
     */
    SysUser getOrCreateWecomUser(String wecomUserId, String nickname);
}
