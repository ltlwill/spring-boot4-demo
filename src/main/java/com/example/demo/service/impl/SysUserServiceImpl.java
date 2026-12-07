package com.example.demo.service.impl;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.example.demo.entity.SysUser;
import com.example.demo.mapper.SysUserMapper;
import com.example.demo.service.SysUserService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 系统用户业务实现。
 *
 * <p>{@code @DS("master")} 指定该类使用名为 master 的数据源。多数据源由
 * dynamic-datasource 提供，可在方法或类上通过 {@code @DS} 自由切换，
 * 也可在配置文件中快速新增数据源。</p>
 *
 * @author example
 */
@Service
@DS("master")
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_NICKNAME_LENGTH = 64;

    @Override
    public SysUser getByUsername(String username) {
        return this.getOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .last("limit 1"));
    }

    @Override
    public SysUser getByWecomUserId(String wecomUserId) {
        return this.getOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getWecomUserId, wecomUserId)
                .last("limit 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysUser getOrCreateWecomUser(String wecomUserId, String nickname) {
        SysUser user = getByWecomUserId(wecomUserId);
        if (user != null) {
            return user;
        }

        SysUser created = new SysUser();
        created.setUsername(buildWecomUsername(wecomUserId));
        created.setNickname(buildNickname(wecomUserId, nickname));
        created.setWecomUserId(wecomUserId);
        created.setStatus(1);
        try {
            this.save(created);
            return created;
        } catch (DuplicateKeyException e) {
            // 并发首次登录或用户名冲突时回查；仍无绑定记录则改用哈希用户名重试
            user = getByWecomUserId(wecomUserId);
            if (user != null) {
                return user;
            }
            created.setUsername("wx_" + DigestUtil.md5Hex(wecomUserId));
            this.save(created);
            return created;
        }
    }

    private String buildWecomUsername(String wecomUserId) {
        String username = "wx_" + wecomUserId;
        return username.length() <= MAX_USERNAME_LENGTH ? username : "wx_" + DigestUtil.md5Hex(wecomUserId);
    }

    private String buildNickname(String wecomUserId, String nickname) {
        String displayName = StrUtil.blankToDefault(nickname, wecomUserId);
        return displayName.length() <= MAX_NICKNAME_LENGTH
                ? displayName
                : displayName.substring(0, MAX_NICKNAME_LENGTH);
    }
}
