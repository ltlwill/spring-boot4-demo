package com.fourdspace.admin.service.impl;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;
import com.fourdspace.admin.entity.SysUser;
import com.fourdspace.admin.mapper.SysUserMapper;
import com.fourdspace.admin.service.SysUserService;
import com.fourdspace.admin.service.SysRoleService;
import com.fourdspace.admin.mapper.SysRoleMapper;
import com.fourdspace.admin.dto.UserRequest;
import com.fourdspace.admin.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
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
 * @author 4dspace
 */
@Service
@DS("master")
@RequiredArgsConstructor
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private final SysRoleService roleService;
    private final SysRoleMapper roleMapper;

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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean createManagedUser(UserRequest request) {
        roleService.lockAndCheck("user:add");
        if (StrUtil.isBlank(request.password())) {
            throw new BusinessException("请设置初始密码");
        }
        SysUser user = new SysUser();
        user.setUsername(request.username().trim());
        user.setNickname(StrUtil.trimToEmpty(request.nickname()));
        user.setPassword(BCrypt.hashpw(request.password()));
        user.setStatus(request.status());
        user.setVersion(0);
        try {
            return save(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("用户名已存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateManagedUser(UserRequest request) {
        roleService.lockAndCheck("user:update");
        if (request.id() == null) {
            throw new BusinessException("用户 ID 不能为空");
        }
        SysUser existing = baseMapper.lockById(request.id());
        if (existing == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        roleService.checkManageableUser(request.id());
        if (request.id() == 1L && request.status() != 1) {
            throw new BusinessException("不能禁用内置管理员");
        }
        if (request.version() == null || !Objects.equals(existing.getVersion(), request.version())) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        SysUser changed = new SysUser();
        changed.setId(request.id());
        changed.setNickname(StrUtil.trimToEmpty(request.nickname()));
        changed.setStatus(request.status());
        changed.setVersion(request.version());
        if (!updateById(changed)) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean removeManagedUser(long id) {
        roleService.lockAndCheck("user:delete");
        if (id == 1L) {
            throw new BusinessException("不能删除内置管理员");
        }
        if (baseMapper.lockById(id) == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        roleService.checkManageableUser(id);
        roleMapper.deleteUserRoles(id);
        if (!removeById(id)) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysUser authenticate(String username, String rawPassword) {
        SysUser user = getByUsername(StrUtil.trim(username));
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || StrUtil.isBlank(user.getPassword()) || !verifyPassword(rawPassword, user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (!isBcryptHash(user.getPassword())) {
            // 存量明文密码登录成功后自动升级为 BCrypt
            SysUser upgraded = new SysUser();
            upgraded.setId(user.getId());
            upgraded.setPassword(BCrypt.hashpw(rawPassword));
            upgraded.setVersion(user.getVersion());
            updateById(upgraded);
        }
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean resetPassword(long id, String rawPassword) {
        roleService.lockAndCheck("user:reset-password");
        SysUser existing = baseMapper.lockById(id);
        if (existing == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        roleService.checkManageableUser(id);
        SysUser changed = new SysUser();
        changed.setId(id);
        changed.setPassword(BCrypt.hashpw(rawPassword));
        changed.setVersion(existing.getVersion());
        if (!updateById(changed)) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    private boolean verifyPassword(String rawPassword, String stored) {
        if (StrUtil.isBlank(rawPassword)) {
            return false;
        }
        if (!isBcryptHash(stored)) {
            return stored.equals(rawPassword);
        }
        try {
            return BCrypt.checkpw(rawPassword, stored);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean isBcryptHash(String password) {
        return password.startsWith("$2");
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
