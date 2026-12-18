package com.fourdspace.admin.common.constant;

/**
 * 在线用户与会话管理相关常量。
 *
 * @author 4dspace
 */
public final class OnlineConstants {

    public static final String PERMISSION_LIST = "online:list";
    public static final String PERMISSION_KICKOUT = "online:kickout";

    public static final String OPER_LOG_MODULE = "在线用户";
    public static final String OPER_LOG_ACTION_KICKOUT_SESSION = "强制下线会话";
    public static final String OPER_LOG_ACTION_KICKOUT_USER = "强制下线用户会话";

    public static final String SESSION_KEY_LOGIN_IP = "loginIp";
    public static final String SESSION_KEY_USER_AGENT = "userAgent";
    public static final String SESSION_KEY_LOGIN_TIME = "loginTime";
    public static final String SESSION_KEY_AUTH_TYPE = "authType";

    public static final int MIN_PAGE_SIZE = 1;
    public static final int MAX_PAGE_SIZE = 100;

    private OnlineConstants() {
    }
}
