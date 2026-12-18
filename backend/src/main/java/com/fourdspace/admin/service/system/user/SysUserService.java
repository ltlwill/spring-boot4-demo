package com.fourdspace.admin.service.system.user;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.AuthConstants;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
import com.fourdspace.admin.dto.system.user.UserExportRow;
import com.fourdspace.admin.dto.system.user.UserImportRow;
import com.fourdspace.admin.dto.system.user.UserRequest;
import com.fourdspace.admin.entity.system.dept.SysDept;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.role.SysRoleMapper;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import com.fourdspace.admin.service.system.config.SysConfigService;
import com.fourdspace.admin.service.system.dept.SysDeptService;
import com.fourdspace.admin.service.system.role.SysRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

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
    private final SysConfigService sysConfigService;
    private final SysDeptService deptService;

    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_NICKNAME_LENGTH = 64;
    private static final int MAX_PASSWORD_LENGTH = 64;
    private static final int MAX_PHONE_LENGTH = 32;
    private static final int MAX_EMAIL_LENGTH = 128;
    private static final int MAX_REMARK_LENGTH = 200;
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PASSWORD_LETTER_DIGIT_PATTERN = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).*$");

    /**
     * 分页查询用户列表。
     *
     * @param username 用户名，模糊匹配
     * @param nickname 昵称，模糊匹配
     * @param phone    手机号，模糊匹配
     * @param status   状态过滤
     * @return 分页结果
     */
    public IPage<SysUser> page(long current, long size, String username, String nickname, String phone,
                               Integer status, Long deptId) {
        IPage<SysUser> page = userMapper.selectPage(new Page<>(current, size),
                buildManagedQuery(username, nickname, phone, status, deptId).orderByDesc(SysUser::getId));
        fillDeptInfo(page.getRecords());
        return page;
    }

    /**
     * 根据 ID 查询用户。
     *
     * @param id 用户 ID
     * @return 用户对象，不存在返回 null
     */
    public SysUser getById(long id) {
        SysUser user = userMapper.selectById(id);
        if (user != null) {
            fillDeptInfo(List.of(user));
        }
        return user;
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
        validatePasswordLength(request.password());
        ensurePhoneAvailable(request.phone(), null);
        SysDept dept = deptService.requireAssignableDept(request.deptId(), null);
        SysUser user = new SysUser();
        user.setUsername(request.username().trim());
        user.setNickname(StrUtil.trimToEmpty(request.nickname()));
        user.setPhone(StrUtil.trimToNull(request.phone()));
        user.setGender(request.gender() == null ? 0 : request.gender());
        user.setEmail(StrUtil.trimToNull(request.email()));
        user.setRemark(StrUtil.trimToNull(request.remark()));
        user.setDeptId(dept == null ? null : dept.getId());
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
        SysDept dept = deptService.requireAssignableDept(request.deptId(), existing.getDeptId());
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
                    .set(SysUser::getRemark, StrUtil.trimToNull(request.remark()))
                    .set(SysUser::getDeptId, dept == null ? null : dept.getId())) <= 0) {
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
        String normalizedUsername = StrUtil.trim(username);
        int maxFailCount = sysConfigService.getLoginMaxFailCount();
        if (maxFailCount > 0 && StrUtil.isNotBlank(normalizedUsername)) {
            ensureNotLocked(normalizedUsername);
        }
        SysUser user = StrUtil.isBlank(normalizedUsername) ? null : getByUsername(normalizedUsername);
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || StrUtil.isBlank(user.getPassword()) || !verifyPassword(rawPassword, user.getPassword())) {
            recordLoginFailure(normalizedUsername, maxFailCount);
            throw new BusinessException(AuthConstants.LOGIN_FAILED_MESSAGE);
        }
        clearLoginFailure(normalizedUsername);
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
        validatePasswordLength(rawPassword);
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
        validatePasswordLength(newPassword);
        SysUser changed = new SysUser();
        changed.setId(userId);
        changed.setPassword(BCrypt.hashpw(newPassword));
        changed.setVersion(existing.getVersion());
        if (userMapper.updateById(changed) <= 0) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }

    public byte[] exportUsers(String username, String nickname, String phone, Integer status, Long deptId) {
        if (status != null && status != 0 && status != 1) {
            throw new BusinessException("状态参数不正确");
        }
        LambdaQueryWrapper<SysUser> query = buildManagedQuery(username, nickname, phone, status, deptId);
        Long count = userMapper.selectCount(query);
        if (count != null && count > ExcelSupport.MAX_EXPORT_ROWS) {
            throw new BusinessException("导出数据超过 " + ExcelSupport.MAX_EXPORT_ROWS + " 行，请缩小筛选范围后重试");
        }
        query.orderByDesc(SysUser::getId);
        List<SysUser> users = userMapper.selectList(query);
        fillDeptInfo(users);
        List<UserExportRow> rows = users.stream()
                .map(this::toUserExportRow)
                .toList();
        return ExcelSupport.write(rows, UserExportRow.class, ExcelConstants.SHEET_USER);
    }

    public byte[] userImportTemplate() {
        return ExcelSupport.write(List.of(), UserImportRow.class, ExcelConstants.SHEET_USER);
    }

    @Transactional(rollbackFor = Exception.class)
    public ExcelImportResult importUsers(MultipartFile file) {
        roleService.lockAndCheck(ExcelConstants.PERMISSION_USER_IMPORT);
        byte[] content = ExcelSupport.readImportBytes(file);
        List<ExcelSupport.SheetRow<UserImportRow>> rows = ExcelSupport.readSheetByIndex(
                content, UserImportRow.class, 0, ExcelSupport.MAX_IMPORT_ROWS);
        if (rows.isEmpty()) {
            throw new BusinessException("导入文件没有可导入的数据");
        }

        Map<String, SysDept> deptByCode = deptService.mapByCodeLowercase();
        Map<String, SysUser> existingByUsername = new HashMap<>();
        Map<String, SysUser> existingByPhone = new HashMap<>();
        for (SysUser user : userMapper.selectList(null)) {
            if (user.getUsername() != null) {
                existingByUsername.put(user.getUsername().toLowerCase(Locale.ROOT), user);
            }
            if (user.getPhone() != null) {
                existingByPhone.put(user.getPhone(), user);
            }
        }

        int minPasswordLength = sysConfigService.getPasswordMinLength();
        Set<String> seenUsernames = new HashSet<>();
        Map<String, Integer> seenPhones = new HashMap<>();
        List<ExcelImportResult.RowError> errors = new ArrayList<>();
        List<UserImportPlan> plans = new ArrayList<>();

        for (ExcelSupport.SheetRow<UserImportRow> sheetRow : rows) {
            UserImportRow row = sheetRow.data();
            List<String> rowErrors = new ArrayList<>();

            String username = StrUtil.trim(row.getUsername());
            SysUser existing = null;
            if (StrUtil.isBlank(username)) {
                rowErrors.add("用户名不能为空");
            } else if (username.length() > MAX_USERNAME_LENGTH) {
                rowErrors.add("用户名不能超过" + MAX_USERNAME_LENGTH + "个字符");
            } else {
                String usernameKey = username.toLowerCase(Locale.ROOT);
                if (!seenUsernames.add(usernameKey)) {
                    rowErrors.add("用户名在文件中重复：" + username);
                }
                existing = existingByUsername.get(usernameKey);
                if ("admin".equals(usernameKey) || (existing != null && existing.getId() != null && existing.getId() == 1L)) {
                    rowErrors.add("内置管理员不允许通过导入修改");
                }
            }

            String nickname = StrUtil.trimToEmpty(row.getNickname());
            if (nickname.length() > MAX_NICKNAME_LENGTH) {
                rowErrors.add("昵称不能超过" + MAX_NICKNAME_LENGTH + "个字符");
            }

            String phone = StrUtil.trimToNull(row.getPhone());
            if (phone != null) {
                if (phone.length() > MAX_PHONE_LENGTH || !PHONE_PATTERN.matcher(phone).matches()) {
                    rowErrors.add("手机号格式不正确");
                } else {
                    if (seenPhones.putIfAbsent(phone, sheetRow.rowNumber()) != null) {
                        rowErrors.add("手机号在文件中重复：" + phone);
                    }
                    SysUser phoneOwner = existingByPhone.get(phone);
                    if (phoneOwner != null && (existing == null || !Objects.equals(phoneOwner.getId(), existing.getId()))) {
                        rowErrors.add("手机号已存在：" + phone);
                    }
                }
            }

            Integer gender = parseImportGender(row.getGender(), rowErrors);

            String email = StrUtil.trimToNull(row.getEmail());
            if (email != null) {
                if (email.length() > MAX_EMAIL_LENGTH) {
                    rowErrors.add("邮箱不能超过" + MAX_EMAIL_LENGTH + "个字符");
                } else if (!EMAIL_PATTERN.matcher(email).matches()) {
                    rowErrors.add("邮箱格式不正确");
                }
            }

            String remark = StrUtil.trimToNull(row.getRemark());
            if (remark != null && remark.length() > MAX_REMARK_LENGTH) {
                rowErrors.add("备注不能超过" + MAX_REMARK_LENGTH + "个字符");
            }

            String deptCode = StrUtil.trimToNull(row.getDeptCode());
            Long deptId = null;
            if (deptCode != null) {
                SysDept dept = deptByCode.get(deptCode.toLowerCase(Locale.ROOT));
                if (dept == null) {
                    rowErrors.add("部门编码不存在：" + deptCode);
                } else {
                    boolean keepsDisabled = existing != null && Objects.equals(existing.getDeptId(), dept.getId());
                    if (!Objects.equals(dept.getStatus(), 1) && !keepsDisabled) {
                        rowErrors.add("部门已禁用，不能分配用户：" + deptCode);
                    }
                    deptId = dept.getId();
                }
            }

            Integer status = ExcelSupport.parseStatus(row.getStatus(), rowErrors);

            String rawPassword = row.getPassword();
            if (existing == null) {
                validateImportPassword(rawPassword, minPasswordLength, rowErrors);
            }

            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(sheetRow.rowNumber(), String.join("；", rowErrors)));
                continue;
            }
            plans.add(new UserImportPlan(existing, username, nickname, phone, gender, email, remark, deptId, status, rawPassword));
        }

        if (!errors.isEmpty()) {
            return ExcelImportResult.failed(rows.size(), errors);
        }

        for (UserImportPlan plan : plans) {
            if (plan.existing() == null) {
                SysUser user = new SysUser();
                user.setUsername(plan.username());
                user.setNickname(plan.nickname());
                user.setPhone(plan.phone());
                user.setGender(plan.gender());
                user.setEmail(plan.email());
                user.setRemark(plan.remark());
                user.setDeptId(plan.deptId());
                user.setPassword(BCrypt.hashpw(plan.rawPassword()));
                user.setStatus(plan.status());
                user.setVersion(0);
                try {
                    if (userMapper.insert(user) != 1) {
                        throw new BusinessException("导入用户失败，请稍后重试");
                    }
                } catch (DuplicateKeyException e) {
                    throw new BusinessException(duplicateMessage(e));
                }
            } else {
                SysUser existing = plan.existing();
                try {
                    SysUser changed = new SysUser();
                    changed.setId(existing.getId());
                    changed.setVersion(existing.getVersion());
                    changed.setStatus(plan.status());
                    int updated = userMapper.update(changed, Wrappers.<SysUser>lambdaUpdate()
                            .eq(SysUser::getId, existing.getId())
                            .set(SysUser::getNickname, plan.nickname())
                            .set(SysUser::getPhone, plan.phone())
                            .set(SysUser::getGender, plan.gender())
                            .set(SysUser::getEmail, plan.email())
                            .set(SysUser::getRemark, plan.remark())
                            .set(SysUser::getDeptId, plan.deptId()));
                    if (updated != 1) {
                        throw new BusinessException("数据已变更，请刷新后重试");
                    }
                } catch (DuplicateKeyException e) {
                    throw new BusinessException(duplicateMessage(e));
                }
            }
        }
        return ExcelImportResult.success(rows.size());
    }

    private LambdaQueryWrapper<SysUser> buildManagedQuery(String username, String nickname, String phone,
                                                          Integer status, Long deptId) {
        LambdaQueryWrapper<SysUser> query = Wrappers.<SysUser>lambdaQuery()
                .like(StrUtil.isNotBlank(username), SysUser::getUsername, StrUtil.trim(username))
                .like(StrUtil.isNotBlank(nickname), SysUser::getNickname, StrUtil.trim(nickname))
                .like(StrUtil.isNotBlank(phone), SysUser::getPhone, StrUtil.trim(phone))
                .eq(status != null, SysUser::getStatus, status);
        if (deptId != null) {
            query.in(SysUser::getDeptId, deptService.descendantIds(deptId));
        }
        return query;
    }

    private void fillDeptInfo(List<SysUser> users) {
        if (users == null || users.isEmpty()) {
            return;
        }
        Map<Long, SysDept> deptMap = deptService.mapById();
        for (SysUser user : users) {
            if (user == null) {
                continue;
            }
            SysDept dept = user.getDeptId() == null ? null : deptMap.get(user.getDeptId());
            user.setDeptCode(dept == null ? null : dept.getDeptCode());
            user.setDeptName(dept == null ? null : dept.getDeptName());
            user.setDeptNameEn(dept == null ? null : dept.getDeptNameEn());
        }
    }

    private UserExportRow toUserExportRow(SysUser user) {
        return new UserExportRow(
                ExcelSupport.escapeFormula(user.getUsername()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(user.getNickname())),
                ExcelSupport.escapeFormula(user.getPhone()),
                genderLabel(user.getGender()),
                ExcelSupport.escapeFormula(user.getEmail()),
                ExcelSupport.escapeFormula(user.getDeptCode()),
                ExcelSupport.escapeFormula(user.getDeptName()),
                user.getStatus() != null && user.getStatus() == 1
                        ? ExcelConstants.TEXT_ENABLED : ExcelConstants.TEXT_DISABLED,
                ExcelSupport.escapeFormula(user.getRemark()));
    }

    private String genderLabel(Integer gender) {
        if (gender == null) {
            return ExcelConstants.TEXT_GENDER_UNKNOWN;
        }
        return switch (gender) {
            case 1 -> ExcelConstants.TEXT_GENDER_MALE;
            case 2 -> ExcelConstants.TEXT_GENDER_FEMALE;
            default -> ExcelConstants.TEXT_GENDER_UNKNOWN;
        };
    }

    private Integer parseImportGender(String raw, List<String> errors) {
        String value = StrUtil.trim(raw);
        if (StrUtil.isBlank(value)) {
            return 0;
        }
        return switch (value) {
            case "0", ExcelConstants.TEXT_GENDER_UNKNOWN -> 0;
            case "1", ExcelConstants.TEXT_GENDER_MALE -> 1;
            case "2", ExcelConstants.TEXT_GENDER_FEMALE -> 2;
            default -> {
                errors.add("性别取值不正确（可选：" + ExcelConstants.TEXT_GENDER_UNKNOWN + "、"
                        + ExcelConstants.TEXT_GENDER_MALE + "、" + ExcelConstants.TEXT_GENDER_FEMALE + "）");
                yield 0;
            }
        };
    }

    private void validateImportPassword(String rawPassword, int minPasswordLength, List<String> errors) {
        if (StrUtil.isBlank(rawPassword)) {
            errors.add("新增用户必须填写初始密码");
            return;
        }
        if (rawPassword.length() < minPasswordLength) {
            errors.add("初始密码长度不能少于 " + minPasswordLength + " 个字符");
        } else if (rawPassword.length() > MAX_PASSWORD_LENGTH) {
            errors.add("初始密码不能超过 " + MAX_PASSWORD_LENGTH + " 个字符");
        }
        if (!PASSWORD_LETTER_DIGIT_PATTERN.matcher(rawPassword).matches()) {
            errors.add("初始密码需同时包含字母和数字");
        }
    }

    private record UserImportPlan(SysUser existing, String username, String nickname, String phone,
                                  Integer gender, String email, String remark, Long deptId, Integer status,
                                  String rawPassword) {
    }

    private void validatePasswordLength(String rawPassword) {
        int minLength = sysConfigService.getPasswordMinLength();
        if (rawPassword == null || rawPassword.length() < minLength) {
            throw new BusinessException("密码长度不能少于 " + minLength + " 个字符");
        }
    }

    private void ensureNotLocked(String username) {
        SaTokenDao dao = SaManager.getSaTokenDao();
        String lockKey = AuthConstants.LOGIN_LOCK_KEY_PREFIX + username;
        if (dao.get(lockKey) == null) {
            return;
        }
        long timeout = dao.getTimeout(lockKey);
        if (timeout == -2) {
            return;
        }
        long minutes = timeout > 0 ? Math.max(1, (timeout + 59) / 60) : 0;
        throw new BusinessException(minutes > 0
                ? "登录失败次数过多，请 " + minutes + " 分钟后再试"
                : "登录失败次数过多，请稍后再试");
    }

    private synchronized void recordLoginFailure(String username, int maxFailCount) {
        if (maxFailCount <= 0 || StrUtil.isBlank(username)) {
            return;
        }
        SaTokenDao dao = SaManager.getSaTokenDao();
        String failKey = AuthConstants.LOGIN_FAIL_KEY_PREFIX + username;
        String lockKey = AuthConstants.LOGIN_LOCK_KEY_PREFIX + username;
        int failCount = 0;
        try {
            failCount = Integer.parseInt(StrUtil.blankToDefault(dao.get(failKey), "0"));
        } catch (NumberFormatException ignored) {
            // 异常计数按 0 重新累计
        }
        failCount++;
        if (failCount >= maxFailCount) {
            int lockMinutes = Math.max(1, sysConfigService.getLoginLockMinutes());
            dao.set(lockKey, "1", lockMinutes * 60L);
            dao.delete(failKey);
        } else {
            dao.set(failKey, String.valueOf(failCount), AuthConstants.LOGIN_FAIL_COUNT_TTL_SECONDS);
        }
    }

    private synchronized void clearLoginFailure(String username) {
        if (StrUtil.isBlank(username)) {
            return;
        }
        SaTokenDao dao = SaManager.getSaTokenDao();
        dao.delete(AuthConstants.LOGIN_FAIL_KEY_PREFIX + username);
        dao.delete(AuthConstants.LOGIN_LOCK_KEY_PREFIX + username);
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
