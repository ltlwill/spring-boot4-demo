package com.fourdspace.admin.audit;

/**
 * 登录日志事件类型，对应 sys_login_log.event_type。
 *
 * @author 4dspace
 */
public enum LoginEventType {
    LOGIN(1),
    LOGOUT(2);

    private final int code;

    LoginEventType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
