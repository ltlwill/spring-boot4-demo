package com.fourdspace.admin.common.constant;

/**
 * 数据导入导出相关的常量。
 *
 * @author 4dspace
 */
public final class ExcelConstants {

    private ExcelConstants() {
    }

    public static final String SHEET_USER = "用户";
    public static final String SHEET_ROLE = "角色";
    public static final String SHEET_DICT_TYPE = "字典类型";
    public static final String SHEET_DICT_ITEM = "字典项";

    public static final String PERMISSION_USER_EXPORT = "user:export";
    public static final String PERMISSION_USER_IMPORT = "user:import";
    public static final String PERMISSION_ROLE_EXPORT = "role:export";
    public static final String PERMISSION_ROLE_IMPORT = "role:import";
    public static final String PERMISSION_DICT_EXPORT = "dict:export";
    public static final String PERMISSION_DICT_IMPORT = "dict:import";

    public static final String MODULE_USER = "用户管理";
    public static final String MODULE_ROLE = "角色管理";
    public static final String MODULE_DICT = "数据字典";

    public static final String ACTION_USER_EXPORT = "导出用户";
    public static final String ACTION_USER_TEMPLATE = "下载用户导入模板";
    public static final String ACTION_USER_IMPORT = "导入用户";
    public static final String ACTION_ROLE_EXPORT = "导出角色";
    public static final String ACTION_ROLE_TEMPLATE = "下载角色导入模板";
    public static final String ACTION_ROLE_IMPORT = "导入角色";
    public static final String ACTION_DICT_EXPORT = "导出字典";
    public static final String ACTION_DICT_TEMPLATE = "下载字典导入模板";
    public static final String ACTION_DICT_IMPORT = "导入字典";

    public static final String FILE_PREFIX_USERS = "users";
    public static final String FILE_PREFIX_ROLES = "roles";
    public static final String FILE_PREFIX_DICTS = "dicts";
    public static final String FILE_SUFFIX_TEMPLATE = "-template";

    public static final String TEXT_ENABLED = "启用";
    public static final String TEXT_DISABLED = "禁用";
    public static final String TEXT_GENDER_UNKNOWN = "未知";
    public static final String TEXT_GENDER_MALE = "男";
    public static final String TEXT_GENDER_FEMALE = "女";
}
