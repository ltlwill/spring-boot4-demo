package com.fourdspace.admin.service.system.online;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.audit.ClientIpResolver;
import com.fourdspace.admin.audit.LoginAuthType;
import com.fourdspace.admin.common.api.ResultCode;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.OnlineConstants;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.online.OnlineSessionPage;
import com.fourdspace.admin.dto.system.online.OnlineSessionVO;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 在线用户与会话管理：基于 Sa-Token 全量枚举令牌，对外仅暴露令牌摘要。
 *
 * @author 4dspace
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class OnlineSessionService {

    private final SysUserMapper userMapper;
    private final ClientIpResolver clientIpResolver;

    /**
     * 登录成功后把登录 IP、设备、登录时间与登录方式写入当前令牌的 Token Session。
     */
    public void recordLoginMetadata(LoginAuthType authType) {
        try {
            SaSession session = StpUtil.getTokenSession();
            if (session == null) {
                return;
            }
            HttpServletRequest request = currentRequest();
            String ip = request == null ? null : clientIpResolver.resolveIp(request);
            String ua = request == null ? null : clientIpResolver.resolveUserAgent(request);
            if (ip != null) {
                session.set(OnlineConstants.SESSION_KEY_LOGIN_IP, ip);
            }
            if (ua != null) {
                session.set(OnlineConstants.SESSION_KEY_USER_AGENT, ua);
            }
            session.set(OnlineConstants.SESSION_KEY_LOGIN_TIME, System.currentTimeMillis());
            if (authType != null) {
                session.set(OnlineConstants.SESSION_KEY_AUTH_TYPE, authType.getCode());
            }
        } catch (Exception e) {
            log.warn("记录登录会话元数据失败: {}", e.getMessage());
        }
    }

    public OnlineSessionPage page(long current, long size, String username, String ip) {
        if (current < 1 || size < OnlineConstants.MIN_PAGE_SIZE || size > OnlineConstants.MAX_PAGE_SIZE) {
            throw new BusinessException("分页参数不正确");
        }
        String usernameFilter = StrUtil.trimToNull(username);
        String usernameNeedle = usernameFilter == null ? null : usernameFilter.toLowerCase(Locale.ROOT);
        String ipNeedle = StrUtil.trimToNull(ip);

        String currentToken = StpUtil.getTokenValue();
        List<TokenEntry> entries = enumerateTokens(currentToken);
        Map<Long, SysUser> userMap = loadUsers(entries);

        Map<Long, List<TokenEntry>> grouped = new HashMap<>();
        for (TokenEntry entry : entries) {
            if (ipNeedle != null && (entry.loginIp() == null || !entry.loginIp().contains(ipNeedle))) {
                continue;
            }
            grouped.computeIfAbsent(entry.userId(), key -> new ArrayList<>()).add(entry);
        }

        LocalDateTime now = LocalDateTime.now();
        List<OnlineSessionVO> sessions = new ArrayList<>(grouped.size());
        for (Map.Entry<Long, List<TokenEntry>> group : grouped.entrySet()) {
            Long userId = group.getKey();
            SysUser user = userMap.get(userId);
            String name = user == null ? null : user.getUsername();
            String nickname = user == null ? null : user.getNickname();
            if (usernameNeedle != null) {
                String candidate = name == null ? "" : name.toLowerCase(Locale.ROOT);
                if (!candidate.contains(usernameNeedle)) {
                    continue;
                }
            }
            List<TokenEntry> userEntries = group.getValue();
            TokenEntry primary = userEntries.stream()
                    .max(Comparator
                            .comparing(TokenEntry::current)
                            .thenComparing(TokenEntry::loginTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(TokenEntry::sessionId))
                    .orElseThrow();
            LocalDateTime expireTime = primary.timeoutSeconds() > 0
                    ? now.plusSeconds(primary.timeoutSeconds())
                    : null;
            sessions.add(new OnlineSessionVO(
                    primary.sessionId(),
                    userId,
                    name,
                    nickname,
                    primary.loginIp(),
                    primary.userAgent(),
                    primary.loginTime(),
                    expireTime,
                    primary.authType(),
                    primary.current(),
                    userEntries.size()));
        }
        sessions.sort(Comparator
                .comparing(OnlineSessionVO::current)
                .reversed()
                .thenComparing(OnlineSessionVO::loginTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(OnlineSessionVO::sessionId));

        long total = sessions.size();
        long pages = total == 0 ? 0 : (total + size - 1) / size;
        int fromIndex = (int) Math.min(total, (current - 1) * size);
        int toIndex = (int) Math.min(total, fromIndex + size);
        List<OnlineSessionVO> records = fromIndex >= toIndex
                ? List.of()
                : List.copyOf(sessions.subList(fromIndex, toIndex));
        return new OnlineSessionPage(current, size, total, pages, records);
    }

    /** 当前在线用户数：按登录用户去重，同一账号多端登录只计一次 */
    public long onlineCount() {
        Set<Long> userIds = new HashSet<>();
        for (String token : listTokens()) {
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null) {
                continue;
            }
            if (StpUtil.getTokenTimeout(token) == -2) {
                continue;
            }
            try {
                userIds.add(Long.valueOf(String.valueOf(loginId)));
            } catch (NumberFormatException ignored) {
                // 非数值登录标识不计入用户在线数
            }
        }
        return userIds.size();
    }

    public boolean kickoutSession(String sessionId) {
        String normalized = StrUtil.trimToNull(sessionId);
        if (normalized == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(), "会话标识不能为空");
        }
        String currentToken = StpUtil.getTokenValue();
        List<String> tokens = listTokens();
        for (String token : tokens) {
            if (!sessionIdOf(token).equalsIgnoreCase(normalized)) {
                continue;
            }
            if (token.equals(currentToken)) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(),
                        "不能强制下线当前会话，请使用退出登录");
            }
            StpUtil.logoutByTokenValue(token);
            return true;
        }
        throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "会话不存在或已下线");
    }

    public int kickoutUser(long userId) {
        long currentUserId = StpUtil.getLoginIdAsLong();
        if (userId == currentUserId) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED.getCode(),
                    "不能强制下线当前登录用户，请使用退出登录");
        }
        String targetLoginId = String.valueOf(userId);
        String currentToken = StpUtil.getTokenValue();
        int removed = 0;
        for (String token : listTokens()) {
            if (token.equals(currentToken)) {
                continue;
            }
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null || !targetLoginId.equals(String.valueOf(loginId))) {
                continue;
            }
            StpUtil.logoutByTokenValue(token);
            removed++;
        }
        if (removed == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "该用户当前没有在线会话");
        }
        return removed;
    }

    private List<TokenEntry> enumerateTokens(String currentToken) {
        List<TokenEntry> result = new ArrayList<>();
        for (String token : listTokens()) {
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null) {
                continue;
            }
            Long userId;
            try {
                userId = Long.valueOf(String.valueOf(loginId));
            } catch (NumberFormatException e) {
                continue;
            }
            long timeout = StpUtil.getTokenTimeout(token);
            if (timeout == -2) {
                continue;
            }
            SaSession session = null;
            try {
                session = StpUtil.getStpLogic().getTokenSessionByToken(token, false);
            } catch (Exception ignored) {
                // 旧会话或元数据缺失时按空信息展示
            }
            result.add(new TokenEntry(
                    sessionIdOf(token),
                    userId,
                    readString(session, OnlineConstants.SESSION_KEY_LOGIN_IP),
                    readString(session, OnlineConstants.SESSION_KEY_USER_AGENT),
                    readLoginTime(session),
                    timeout,
                    readAuthType(session),
                    token.equals(currentToken)));
        }
        return result;
    }

    private List<String> listTokens() {
        try {
            List<String> tokens = StpUtil.searchTokenValue("", 0, -1, true);
            if (tokens == null) {
                return List.of();
            }
            String prefix = StpUtil.getStpLogic().splicingKeyTokenValue("");
            List<String> result = new ArrayList<>(tokens.size());
            for (String key : tokens) {
                if (StrUtil.isBlank(key)) {
                    continue;
                }
                String token = key.startsWith(prefix) ? key.substring(prefix.length()) : key;
                if (StrUtil.isNotBlank(token)) {
                    result.add(token);
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("枚举在线令牌失败: {}", e.getMessage());
            return List.of();
        }
    }

    private Map<Long, SysUser> loadUsers(List<TokenEntry> entries) {
        Set<Long> ids = new HashSet<>();
        for (TokenEntry entry : entries) {
            ids.add(entry.userId());
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<SysUser> users = userMapper.selectBatchIds(ids);
        Map<Long, SysUser> map = new HashMap<>(users.size());
        for (SysUser user : users) {
            map.put(user.getId(), user);
        }
        return map;
    }

    private String sessionIdOf(String token) {
        return DigestUtil.sha256Hex(token);
    }

    private String readString(SaSession session, String key) {
        if (session == null) {
            return null;
        }
        Object value = session.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private LocalDateTime readLoginTime(SaSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.get(OnlineConstants.SESSION_KEY_LOGIN_TIME);
        Long millis = null;
        if (value instanceof Number number) {
            millis = number.longValue();
        } else if (value != null) {
            try {
                millis = Long.valueOf(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (millis == null || millis <= 0) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
    }

    private Integer readAuthType(SaSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.get(OnlineConstants.SESSION_KEY_AUTH_TYPE);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.valueOf(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest();
        }
        return null;
    }

    private record TokenEntry(
            String sessionId,
            Long userId,
            String loginIp,
            String userAgent,
            LocalDateTime loginTime,
            long timeoutSeconds,
            Integer authType,
            boolean current
    ) {
    }
}
