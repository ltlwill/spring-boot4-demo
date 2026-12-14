package com.fourdspace.admin.service.system.user;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.user.UserRequest;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.role.SysRoleMapper;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import com.fourdspace.admin.service.system.role.SysRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 系统用户业务：管理端 CRUD、登录校验与企业微信用户绑定。
 *
 * <p>{@code @DS(DataSourceNames.MASTER)} 指定该类使用名为 master 的数据源。多数据源由
 * dynamic-datasource 提供，可在方法或类上通过 {@code @DS} 自由切换，
 * 也可在配置文件中快速新增数据源。</p>
 *
 * @author 4dspace
 */
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysUserService {

    private final SysUserMapper userMapper;
    private final SysRoleService roleService;
    private final SysRoleMapper roleMapper;

    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_NICKNAME_LENGTH = 64;

    /**
     * 分页查询用户列表。
     *
     * @param username 用户名，模糊匹配
     * @param nickname 昵称，模糊匹配
     * @param phone    手机号，模糊匹配
     * @param status   状态过滤
     * @return 分页结果
     */
    public IPage<SysUser> page(long current, long size, String username, String nickname, String phone, Integer status) {
        return userMapper.selectPage(new Page<>(current, size), Wrappers.<SysUser>lambdaQuery()
                .like(StrUtil.isNotBlank(username), SysUser::getUsername, StrUtil.trim(username))
                .like(StrUtil.isNotBlank(nickname), SysUser::getNickname, StrUtil.trim(nickname))
                .like(StrUtil.isNotBlank(phone), SysUser::getPhone, StrUtil.trim(phone))
                .eq(status != null, SysUser::getStatus, status)
                .orderByDesc(SysUser::getId));
    }

    /**
     * 根据 ID 查询用户。
     *
     * @param id 用户 ID
     * @return 用户对象，不存在返回 null
     */
    public SysUser getById(long id) {
        return userMapper.selectById(id);
    }

    /**
     * 根据用户名查询用户。
     *
     * @param username 用户名
     * @return 用户对象，不存在返回 null
     */
    public SysUser getByUsername(String username) {
        return userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .last("limit 1"));
    }

    /**
     * 根据企业微信成员 UserId 查询用户。
     *
     * @param wecomUserId 企业微信成员 UserId
     * @return 用户对象，不存在返回 null
     */
    public SysUser getByWecomUserId(String wecomUserId) {
        return userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getWecomUserId, wecomUserId)
                .last("limit 1"));
    }

    /**
     * 查询企业微信绑定的本地用户，不存在时自动创建。
     *
     * @param wecomUserId 企业微信成员 UserId
     * @param nickname    企业微信成员名称
     * @return 本地用户
     */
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
            userMapper.insert(created);
            return created;
        } catch (DuplicateKeyException e) {
            // 并发首次登录或用户名冲突时回查；仍无绑定记录则改用哈希用户名重试
            user = getByWecomUserId(wecomUserId);
            if (user != null) {
                return user;
            }
            created.setUsername("wx_" + DigestUtil.md5Hex(wecomUserId));
            userMapper.insert(created);
            return created;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean createManagedUser(UserRequest request) {
        roleService.lockAndCheck("user:add");
        if (StrUtil.isBlank(request.password())) {
            throw new BusinessException("请设置初始密码");
        }
        ensurePhoneAvailable(request.phone(), null);
        SysUser user = new SysUser();
        user.setUsername(request.username().trim());
        user.setNickname(StrUtil.trimToEmpty(request.nickname()));
        user.setPhone(StrUtil.trimToNull(request.phone()));
        user.setGender(request.gender() == null ? 0 : request.gender());
        user.setEmail(StrUtil.trimToNull(request.email()));
        user.setRemark(StrUtil.trimToNull(request.remark()));
        user.setPassword(BCrypt.hashpw(request.password()));
        user.setStatus(request.status());
        user.setVersion(0);
        try {
            return userMapper.insert(user) > 0;
        } catch (DuplicateKeyException e) {
            throw new BusinessException(duplicateMessage(e));
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateManagedUser(UserRequest request) {
        roleService.lockAndCheck("user:update");
        if (request.id() == null) {
            throw new BusinessException("用户 ID 不能为空");
        }
        SysUser existing = userMapper.lockById(request.id());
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
        ensurePhoneAvailable(request.phone(), request.id());
        SysUser changed = new SysUser();
        changed.setId(request.id());
        changed.setVersion(request.version());
        changed.setStatus(request.status());
        try {
            // 显式 set 可把手机号/邮箱/备注清空为 null，默认 updateById 会忽略 null 字段
            if (userMapper.update(changed, Wrappers.<SysUser>lambdaUpdate()
                    .eq(SysUser::getId, request.id())
                    .set(SysUser::getNickname, StrUtil.trimToEmpty(request.nickname()))
                    .set(SysUser::getPhone, StrUtil.trimToNull(request.phone()))
                    .set(SysUser::getGender, request.gender() == null ? 0 : request.gender())
                    .set(SysUser::getEmail, StrUtil.trimToNull(request.email()))
                    .set(SysUser::getRemark, StrUtil.trimToNull(request.remark()))) <= 0) {
                throw new BusinessException("数据已变更，请刷新后重试");
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(duplicateMessage(e));
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeManagedUser(long id) {
        roleService.lockAndCheck("user:delete");
        if (id == 1L) {
            throw new BusinessException("不能删除内置管理员");
        }
        if (userMapper.lockById(id) == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        roleService.checkManageableUser(id);
        roleMapper.deleteUserRoles(id);
        if (userMapper.deleteById(id) <= 0) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    /**
     * 校验账号密码并返回用户；旧版明文密码会在登录成功后自动升级为 BCrypt。
     *
     * @param username    用户名
     * @param rawPassword 明文密码
     * @return 校验通过的用户
     */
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
            userMapper.updateById(upgraded);
        }
        return user;
    }

    /**
     * 重置用户密码（BCrypt 加密存储）。
     *
     * @param id          用户 ID
     * @param rawPassword 新明文密码
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean resetPassword(long id, String rawPassword) {
        roleService.lockAndCheck("user:reset-password");
        SysUser existing = userMapper.lockById(id);
        if (existing == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        roleService.checkManageableUser(id);
        SysUser changed = new SysUser();
        changed.setId(id);
        changed.setPassword(BCrypt.hashpw(rawPassword));
        changed.setVersion(existing.getVersion());
        if (userMapper.updateById(changed) <= 0) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    /**
     * 当前登录用户自助修改密码；尚未设置本地密码的账号（如企业微信自动创建）可跳过旧密码校验。
     *
     * @param userId      用户 ID
     * @param oldPassword 当前密码
     * @param newPassword 新密码
     */
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(long userId, String oldPassword, String newPassword) {
        SysUser existing = userMapper.lockById(userId);
        if (existing == null) {
            throw new BusinessException("用户不存在或已删除");
        }
        String stored = existing.getPassword();
        if (StrUtil.isNotBlank(stored)) {
            if (StrUtil.isBlank(oldPassword)) {
                throw new BusinessException("请输入当前密码");
            }
            if (!verifyPassword(oldPassword, stored)) {
                throw new BusinessException("当前密码不正确");
            }
            if (verifyPassword(newPassword, stored)) {
                throw new BusinessException("新密码不能与当前密码相同");
            }
        }
        SysUser changed = new SysUser();
        changed.setId(userId);
        changed.setPassword(BCrypt.hashpw(newPassword));
        changed.setVersion(existing.getVersion());
        if (userMapper.updateById(changed) <= 0) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }

    /** 写前查重，给前端稳定的「手机号已存在」提示；并发场景仍由唯一索引兜底 */
    private void ensurePhoneAvailable(String phone, Long excludeId) {
        String normalized = StrUtil.trimToNull(phone);
        if (normalized == null) {
            return;
        }
        boolean exists = userMapper.exists(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getPhone, normalized)
                .ne(excludeId != null, SysUser::getId, excludeId));
        if (exists) {
            throw new BusinessException("手机号已存在");
        }
    }

    /** 唯一键冲突按索引名区分用户名与手机号（MySQL 报 uk_phone，H2 报列名 PHONE） */
    private String duplicateMessage(DuplicateKeyException e) {
        String message = e.getMessage();
        String upper = message == null ? "" : message.toUpperCase();
        return upper.contains("UK_PHONE") || upper.contains("PHONE") ? "手机号已存在" : "用户名已存在";
    }

    private boolean verifyPassword(String rawPassword, String stored) {        if (StrUtil.isBlank(rawPassword)) {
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
