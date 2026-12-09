package com.fourdspace.admin.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.fourdspace.admin.entity.SysUser;
import com.fourdspace.admin.dto.UserRequest;

/**
 * 系统用户业务接口。
 *
 * @author 4dspace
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

    boolean createManagedUser(UserRequest request);

    boolean updateManagedUser(UserRequest request);

    boolean removeManagedUser(long id);

    /**
     * 校验账号密码并返回用户；旧版明文密码会在登录成功后自动升级为 BCrypt。
     *
     * @param username    用户名
     * @param rawPassword 明文密码
     * @return 校验通过的用户
     */
    SysUser authenticate(String username, String rawPassword);

    /**
     * 重置用户密码（BCrypt 加密存储）。
     *
     * @param id          用户 ID
     * @param rawPassword 新明文密码
     * @return 是否成功
     */
    boolean resetPassword(long id, String rawPassword);
}
