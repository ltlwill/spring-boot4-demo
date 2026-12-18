package com.fourdspace.admin.service.auth;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fourdspace.admin.audit.AuditLogRecorder;
import com.fourdspace.admin.audit.LoginAuthType;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.WeComProperties;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.service.system.online.OnlineSessionService;
import com.fourdspace.admin.service.system.user.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 企业微信扫码登录。
 *
 * <p>流程：跳转企业微信扫码授权页 → 回调获取 code → 换取成员 UserId →
 * 绑定/创建本地用户 → Sa-Token 登录 → 生成一次性 ticket 跳回前端换取令牌。</p>
 *
 * @author 4dspace
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WeComAuthService {

    private static final String GET_TOKEN_URL = "https://qyapi.weixin.qq.com/cgi-bin/gettoken";
    private static final String GET_USER_INFO_URL = "https://qyapi.weixin.qq.com/cgi-bin/auth/getuserinfo";
    private static final String GET_USER_URL = "https://qyapi.weixin.qq.com/cgi-bin/user/get";

    private static final String STATE_KEY_PREFIX = "wecom:state:";
    private static final String TICKET_KEY_PREFIX = "wecom:ticket:";
    private static final long STATE_TIMEOUT_SECONDS = 600L;
    private static final long TICKET_TIMEOUT_SECONDS = 120L;
    private static final int HTTP_TIMEOUT_MILLIS = 5000;

    private final WeComProperties properties;
    private final SysUserService sysUserService;
    private final AuditLogRecorder auditLogRecorder;
    private final OnlineSessionService onlineSessionService;

    /**
     * 企业微信登录是否已正确配置。
     */
    public boolean isConfigured() {
        return properties.configured();
    }

    /**
     * 构造内嵌二维码登录参数，供前端 WwLogin SDK 渲染二维码。
     */
    public Map<String, Object> buildQrConfig() {
        ensureConfigured();
        Map<String, Object> config = new HashMap<>(4);
        config.put("appid", properties.getCorpId());
        config.put("agentid", properties.getAgentId());
        config.put("redirectUri", properties.getRedirectUri());
        config.put("state", createState());
        return config;
    }

    private String createState() {
        String state = IdUtil.fastSimpleUUID();
        SaManager.getSaTokenDao().set(STATE_KEY_PREFIX + state, properties.getFrontendLoginUrl(),
                STATE_TIMEOUT_SECONDS);
        return state;
    }

    /**
     * 校验并消费 state，返回登录后的前端跳转地址。
     *
     * @return 未匹配到 state 时返回 null
     */
    public String consumeState(String state) {
        if (StrUtil.isBlank(state)) {
            return null;
        }
        String key = STATE_KEY_PREFIX + state;
        String returnUrl = SaManager.getSaTokenDao().get(key);
        if (returnUrl != null) {
            SaManager.getSaTokenDao().delete(key);
        }
        return returnUrl;
    }

    /**
     * 处理企业微信回调：换取成员身份、完成本地登录，并返回带 ticket 的前端跳转地址。
     */
    public String handleCallback(String code, String returnUrl) {
        ensureConfigured();
        String accessToken = fetchAccessToken();
        String userId = fetchUserId(accessToken, code);
        String nickname = fetchNickname(accessToken, userId);
        SysUser user = sysUserService.getOrCreateWecomUser(userId, nickname);
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException("账号已被禁用，请联系管理员");
        }

        StpUtil.login(user.getId());
        onlineSessionService.recordLoginMetadata(LoginAuthType.WECOM);
        auditLogRecorder.recordLoginSuccess(user.getId(), user.getUsername(), LoginAuthType.WECOM);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        Map<String, Object> loginResult = new HashMap<>(4);
        loginResult.put("tokenName", tokenInfo.getTokenName());
        loginResult.put("tokenValue", tokenInfo.getTokenValue());
        loginResult.put("loginId", StpUtil.getLoginId());

        String ticket = IdUtil.fastSimpleUUID();
        SaManager.getSaTokenDao().set(TICKET_KEY_PREFIX + ticket, JSONUtil.toJsonStr(loginResult),
                TICKET_TIMEOUT_SECONDS);
        log.info("企业微信扫码登录成功: wecomUserId={}, loginId={}", userId, user.getId());
        return appendQuery(StrUtil.blankToDefault(returnUrl, properties.getFrontendLoginUrl()),
                "wecomTicket", ticket);
    }

    /**
     * 使用一次性 ticket 换取登录令牌。
     *
     * @return ticket 不存在或已过期时返回 null
     */
    public Map<String, Object> exchangeTicket(String ticket) {
        if (StrUtil.isBlank(ticket)) {
            return null;
        }
        String key = TICKET_KEY_PREFIX + ticket;
        String value = SaManager.getSaTokenDao().get(key);
        if (value == null) {
            return null;
        }
        SaManager.getSaTokenDao().delete(key);
        JSONObject json = JSONUtil.parseObj(value);
        Map<String, Object> result = new HashMap<>(4);
        result.put("tokenName", json.getStr("tokenName"));
        result.put("tokenValue", json.getStr("tokenValue"));
        result.put("loginId", json.getStr("loginId"));
        return result;
    }

    private String fetchAccessToken() {
        JSONObject response = getJson(GET_TOKEN_URL
                + "?corpid=" + encode(properties.getCorpId())
                + "&corpsecret=" + encode(properties.getSecret()));
        checkError(response, "获取企业微信 access_token");
        String accessToken = response.getStr("access_token");
        if (StrUtil.isBlank(accessToken)) {
            log.error("企业微信 access_token 为空: {}", response);
            throw new BusinessException("企业微信授权失败，请稍后重试");
        }
        return accessToken;
    }

    private String fetchUserId(String accessToken, String code) {
        JSONObject response = getJson(GET_USER_INFO_URL
                + "?access_token=" + encode(accessToken)
                + "&code=" + encode(code));
        checkError(response, "获取企业微信成员信息");
        String userId = StrUtil.blankToDefault(response.getStr("UserId"), response.getStr("userid"));
        if (StrUtil.isBlank(userId)) {
            throw new BusinessException("仅企业成员可登录，请使用企业微信成员身份扫码");
        }
        return userId;
    }

    private String fetchNickname(String accessToken, String userId) {
        try {
            JSONObject response = getJson(GET_USER_URL
                    + "?access_token=" + encode(accessToken)
                    + "&userid=" + encode(userId));
            if (response.getInt("errcode", 0) != 0) {
                log.warn("获取企业微信成员详情失败，昵称回退为 UserId: errcode={}, errmsg={}",
                        response.getInt("errcode"), response.getStr("errmsg"));
                return null;
            }
            return response.getStr("name");
        } catch (Exception e) {
            log.warn("获取企业微信成员详情异常，昵称回退为 UserId: {}", e.getMessage());
            return null;
        }
    }

    private JSONObject getJson(String url) {
        String body = HttpUtil.createGet(url).timeout(HTTP_TIMEOUT_MILLIS).execute().body();
        if (StrUtil.isBlank(body)) {
            throw new BusinessException("企业微信服务无响应，请稍后重试");
        }
        try {
            return JSONUtil.parseObj(body);
        } catch (Exception e) {
            log.error("解析企业微信响应失败: {}", body, e);
            throw new BusinessException("企业微信授权失败，请稍后重试");
        }
    }

    private void checkError(JSONObject response, String action) {
        int errcode = response.getInt("errcode", 0);
        if (errcode != 0) {
            log.error("{}失败: errcode={}, errmsg={}", action, errcode, response.getStr("errmsg"));
            String message = switch (errcode) {
                case 40001, 40013, 40056 -> "企业微信应用配置有误，请联系管理员";
                case 60020 -> "服务器出口 IP 未加入企业微信可信 IP，请联系管理员";
                case 40029, 42003 -> "授权码已失效，请重新扫码";
                default -> "企业微信授权失败，请稍后重试";
            };
            throw new BusinessException(message);
        }
    }

    private void ensureConfigured() {
        if (!properties.configured()) {
            throw new BusinessException("企业微信登录未启用或配置不完整");
        }
    }

    private String appendQuery(String url, String name, String value) {
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + name + "=" + encode(value);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
