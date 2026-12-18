package com.fourdspace.admin.audit;

/**
 * 登录认证方式，对应 sys_login_log.auth_type。
 *
 * @author 4dspace
 */
public enum LoginAuthType {
    PASSWORD(1),
    WECOM(2),
    SESSION(3);

    private final int code;

    LoginAuthType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
