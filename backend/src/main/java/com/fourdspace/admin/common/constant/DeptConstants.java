package com.fourdspace.admin.common.constant;

/**
 * 部门管理相关常量。
 *
 * @author 4dspace
 */
public final class DeptConstants {

    public static final String PERMISSION_LIST = "dept:list";
    public static final String PERMISSION_ADD = "dept:add";
    public static final String PERMISSION_UPDATE = "dept:update";
    public static final String PERMISSION_DELETE = "dept:delete";

    public static final String PERMISSION_USER_LIST = "user:list";
    public static final String PERMISSION_USER_ADD = "user:add";
    public static final String PERMISSION_USER_UPDATE = "user:update";

    public static final String OPER_LOG_MODULE = "部门管理";
    public static final String OPER_LOG_ACTION_CREATE = "新增部门";
    public static final String OPER_LOG_ACTION_UPDATE = "修改部门";
    public static final String OPER_LOG_ACTION_DELETE = "删除部门";

    public static final long ROOT_PARENT_ID = 0L;
    public static final String ROOT_ANCESTORS = "0,";

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    private DeptConstants() {
    }
}
