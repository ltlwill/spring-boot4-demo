package com.fourdspace.admin.common.constant;

/**
 * 系统参数相关常量。
 *
 * @author 4dspace
 */
public final class SysConfigConstants {

    public static final String GROUP_AUDIT = "audit";
    public static final String GROUP_UPLOAD = "upload";
    public static final String GROUP_LOGIN = "login";

    public static final String KEY_AUDIT_OPER_LOG_ENABLED = "audit.oper-log.enabled";
    public static final String KEY_AUDIT_LOGIN_LOG_ENABLED = "audit.login-log.enabled";
    public static final String KEY_FILE_UPLOAD_MAX_SIZE = "file.upload.max-size";
    public static final String KEY_FILE_UPLOAD_ALLOWED_EXTS = "file.upload.allowed-exts";
    public static final String KEY_AUTH_AUTO_LOGIN_DAYS = "auth.auto-login-days";
    public static final String KEY_AUTH_LOGIN_MAX_FAIL_COUNT = "auth.login.max-fail-count";
    public static final String KEY_AUTH_LOGIN_LOCK_MINUTES = "auth.login.lock-minutes";
    public static final String KEY_AUTH_PASSWORD_MIN_LENGTH = "auth.password.min-length";

    public static final String VALUE_TYPE_BOOLEAN = "boolean";
    public static final String VALUE_TYPE_NUMBER = "number";
    public static final String VALUE_TYPE_STRING = "string";
    public static final String VALUE_TRUE = "true";
    public static final String VALUE_FALSE = "false";

    public static final int MIN_UPLOAD_MAX_SIZE_MB = 1;
    public static final int MAX_UPLOAD_MAX_SIZE_MB = 100;
    public static final int MIN_AUTO_LOGIN_DAYS = 1;
    public static final int MAX_AUTO_LOGIN_DAYS = 365;
    public static final int MIN_LOGIN_MAX_FAIL_COUNT = 0;
    public static final int MAX_LOGIN_MAX_FAIL_COUNT = 100;
    public static final int MIN_LOGIN_LOCK_MINUTES = 1;
    public static final int MAX_LOGIN_LOCK_MINUTES = 1440;
    public static final int MIN_PASSWORD_MIN_LENGTH = 6;
    public static final int MAX_PASSWORD_MIN_LENGTH = 64;
    public static final int MAX_STRING_VALUE_LENGTH = 500;

    /** 系统参数本地缓存有效期（毫秒） */
    public static final long CACHE_TTL_MILLIS = 30_000L;

    public static final String PERMISSION_LIST = "config:list";
    public static final String PERMISSION_EDIT = "config:edit";

    public static final String OPER_LOG_MODULE = "系统设置";
    public static final String OPER_LOG_ACTION_UPDATE = "修改系统配置";

    private SysConfigConstants() {
    }
}
