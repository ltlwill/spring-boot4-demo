package com.fourdspace.admin.common.constant;

/**
 * 系统参数相关常量。
 *
 * @author 4dspace
 */
public final class SysConfigConstants {

    public static final String GROUP_AUDIT = "audit";

    public static final String KEY_AUDIT_OPER_LOG_ENABLED = "audit.oper-log.enabled";
    public static final String KEY_AUDIT_LOGIN_LOG_ENABLED = "audit.login-log.enabled";

    public static final String VALUE_TYPE_BOOLEAN = "boolean";
    public static final String VALUE_TRUE = "true";
    public static final String VALUE_FALSE = "false";

    public static final String PERMISSION_LIST = "config:list";
    public static final String PERMISSION_EDIT = "config:edit";

    public static final String OPER_LOG_MODULE = "系统设置";
    public static final String OPER_LOG_ACTION_UPDATE = "修改系统配置";

    private SysConfigConstants() {
    }
}
