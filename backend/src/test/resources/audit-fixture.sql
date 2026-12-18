DELETE FROM sys_oper_log;
DELETE FROM sys_login_log;

INSERT INTO sys_menu (id, parent_id, menu_name, menu_name_en, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (30, 2, '操作日志', 'Operation Logs', 'menu.operLog', 2, 'system/oper-log', 'oper-log:list', 'history', 70, 1, 1, 1),
       (31, 30, '删除操作日志', NULL, NULL, 3, NULL, 'oper-log:delete', NULL, 1, 1, 1, 1),
       (32, 30, '清理操作日志', NULL, NULL, 3, NULL, 'oper-log:clean', NULL, 2, 1, 1, 1),
       (33, 30, '导出操作日志', NULL, NULL, 3, NULL, 'oper-log:export', NULL, 3, 1, 1, 1),
       (34, 2, '登录日志', 'Login Logs', 'menu.loginLog', 2, 'system/login-log', 'login-log:list', 'clipboard-list', 80, 1, 1, 1),
       (35, 34, '删除登录日志', NULL, NULL, 3, NULL, 'login-log:delete', NULL, 1, 1, 1, 1),
       (36, 34, '清理登录日志', NULL, NULL, 3, NULL, 'login-log:clean', NULL, 2, 1, 1, 1),
       (37, 34, '导出登录日志', NULL, NULL, 3, NULL, 'login-log:export', NULL, 3, 1, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 30), (1, 31), (1, 32), (1, 33), (1, 34), (1, 35), (1, 36), (1, 37);
