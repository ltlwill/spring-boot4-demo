DELETE FROM sys_oper_log;
DELETE FROM sys_login_log;
DELETE FROM sys_config;

INSERT INTO sys_config (id, config_key, config_value, value_type, config_group, config_name, config_name_en, description, description_en, sort_order)
VALUES (1, 'audit.oper-log.enabled', 'true', 'boolean', 'audit', '操作日志开关', 'Operation log switch', '是否记录后台操作日志', 'Whether to record admin operation logs', 1),
       (2, 'audit.login-log.enabled', 'true', 'boolean', 'audit', '登录日志开关', 'Login log switch', '是否记录登录日志', 'Whether to record login logs', 2);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_name_en, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (40, 2, '系统设置', 'System Settings', 'menu.sysConfig', 2, 'system/config', 'config:list', 'wrench', 90, 1, 1, 1),
       (41, 40, '修改系统设置', 'Edit system settings', NULL, 3, NULL, 'config:edit', NULL, 1, 1, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES (1, 40), (1, 41);
