package com.fourdspace.admin.common.constant;

/**
 * 登录认证安全相关常量。
 *
 * @author 4dspace
 */
public final class AuthConstants {

    public static final String LOGIN_FAIL_KEY_PREFIX = "auth:login:fail:";
    public static final String LOGIN_LOCK_KEY_PREFIX = "auth:login:lock:";
    /** 连续失败计数保留 24 小时 */
    public static final long LOGIN_FAIL_COUNT_TTL_SECONDS = 24 * 60 * 60L;

    public static final String LOGIN_FAILED_MESSAGE = "用户名或密码错误";

    private AuthConstants() {
    }
}
