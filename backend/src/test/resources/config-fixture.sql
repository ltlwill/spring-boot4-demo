DELETE FROM sys_oper_log;
DELETE FROM sys_login_log;
DELETE FROM sys_config;

INSERT INTO sys_config (id, config_key, config_value, value_type, config_group, config_name, config_name_en, description, description_en, sort_order)
VALUES (1, 'audit.oper-log.enabled', 'true', 'boolean', 'audit', '操作日志开关', 'Operation log switch', '是否记录后台操作日志', 'Whether to record admin operation logs', 1),
       (2, 'audit.login-log.enabled', 'true', 'boolean', 'audit', '登录日志开关', 'Login log switch', '是否记录登录日志', 'Whether to record login logs', 2),
       (3, 'file.upload.max-size', '50', 'number', 'upload', '单文件上传上限（MB）', 'Max upload size (MB)', '单个文件允许上传的最大大小（1-100 MB），受服务器 100MB 硬上限约束', 'Maximum size of a single uploaded file (1-100 MB), limited by the server 100MB hard limit', 1),
       (4, 'file.upload.allowed-exts', 'jpg,jpeg,png,gif,webp,bmp,svg,pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,html,htm,js,css,java,cmd,bat,json,yml,yaml,sh,zip,rar,7z,mp4,mp3,wav', 'string', 'upload', '允许上传的扩展名', 'Allowed upload extensions', '允许上传的文件扩展名，使用英文逗号分隔', 'Allowed file extensions separated by commas', 2),
       (5, 'auth.auto-login-days', '30', 'number', 'login', '自动登录有效天数', 'Auto-login validity days', '勾选自动登录后令牌的有效天数（1-365）', 'Token validity days after checking auto-login (1-365)', 1),
       (6, 'auth.login.max-fail-count', '5', 'number', 'login', '登录失败次数上限', 'Max login failures', '连续登录失败达到该次数后锁定账号，0 表示不限制（0-100）', 'Lock the account after this many consecutive login failures, 0 means unlimited (0-100)', 2),
       (7, 'auth.login.lock-minutes', '15', 'number', 'login', '账号锁定时长（分钟）', 'Account lock minutes', '达到失败次数上限后的锁定时长（1-1440）', 'Lock duration after reaching the failure limit (1-1440 minutes)', 3),
       (8, 'auth.password.min-length', '8', 'number', 'login', '密码最小长度', 'Minimum password length', '新增、重置、修改密码时的最小长度（6-64）', 'Minimum length for creating, resetting and changing passwords (6-64)', 4);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_name_en, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (40, 2, '系统设置', 'System Settings', 'menu.sysConfig', 2, 'system/config', 'config:list', 'wrench', 90, 1, 1, 1),
       (41, 40, '修改系统设置', 'Edit system settings', NULL, 3, NULL, 'config:edit', NULL, 1, 1, 1, 1),
       (42, 2, '在线用户', 'Online users', 'menu.online', 2, 'system/online', 'online:list', 'activity', 95, 1, 1, 1),
       (43, 42, '强制下线', 'Force logout', NULL, 3, NULL, 'online:kickout', NULL, 1, 1, 1, 1),
       (44, 3, '导出用户', 'Export users', NULL, 3, NULL, 'user:export', NULL, 6, 1, 1, 1),
       (45, 3, '导入用户', 'Import users', NULL, 3, NULL, 'user:import', NULL, 7, 1, 1, 1),
       (46, 8, '导出角色', 'Export roles', NULL, 3, NULL, 'role:export', NULL, 5, 1, 1, 1),
       (47, 8, '导入角色', 'Import roles', NULL, 3, NULL, 'role:import', NULL, 6, 1, 1, 1),
       (48, 18, '导出字典', 'Export dictionaries', NULL, 3, NULL, 'dict:export', NULL, 4, 1, 1, 1),
       (49, 18, '导入字典', 'Import dictionaries', NULL, 3, NULL, 'dict:import', NULL, 5, 1, 1, 1),
       (50, 2, '部门管理', 'Departments', 'menu.dept', 2, 'system/dept', 'dept:list', 'building-2', 15, 1, 1, 1),
       (51, 50, '新增部门', 'Add department', NULL, 3, NULL, 'dept:add', NULL, 1, 1, 1, 1),
       (52, 50, '编辑部门', 'Edit department', NULL, 3, NULL, 'dept:update', NULL, 2, 1, 1, 1),
       (53, 50, '删除部门', 'Delete department', NULL, 3, NULL, 'dept:delete', NULL, 3, 1, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES (1, 40), (1, 41), (1, 42), (1, 43), (1, 44), (1, 45), (1, 46), (1, 47), (1, 48), (1, 49), (1, 50), (1, 51), (1, 52), (1, 53);
