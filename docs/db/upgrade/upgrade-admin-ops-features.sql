-- ===================================================================
-- V6 后台运维增强（仅本项目 adm_db）
-- 1) 系统参数：上传限制、登录策略（sys_config 新增 6 项）
-- 2) 在线用户菜单与强制下线按钮权限
-- 3) 用户、角色、字典模块的导入导出按钮权限
-- 4) 操作日志类型补充“导入”（7）
-- 幂等：配置与菜单先判重，授权使用 INSERT IGNORE。
-- ===================================================================

-- -------------------------------------------------------------------
-- 系统参数：上传限制
-- -------------------------------------------------------------------
INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'file.upload.max-size', '50', 'number', 'upload', '单文件上传上限（MB）', 'Max upload size (MB)',
       '单个文件允许上传的最大大小（1-100 MB），受服务器 100MB 硬上限约束', 'Maximum size of a single uploaded file (1-100 MB), limited by the server 100MB hard limit',
       1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'file.upload.max-size');

INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'file.upload.allowed-exts', 'jpg,jpeg,png,gif,webp,bmp,svg,pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,html,htm,js,css,java,cmd,bat,json,yml,yaml,sh,zip,rar,7z,mp4,mp3,wav', 'string', 'upload', '允许上传的扩展名', 'Allowed upload extensions',
       '允许上传的文件扩展名，使用英文逗号分隔', 'Allowed file extensions separated by commas',
       2, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'file.upload.allowed-exts');

-- -------------------------------------------------------------------
-- 系统参数：登录策略
-- -------------------------------------------------------------------
INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'auth.auto-login-days', '30', 'number', 'login', '自动登录有效天数', 'Auto-login validity days',
       '勾选自动登录后令牌的有效天数（1-365）', 'Token validity days after checking auto-login (1-365)',
       1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'auth.auto-login-days');

INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'auth.login.max-fail-count', '5', 'number', 'login', '登录失败次数上限', 'Max login failures',
       '连续登录失败达到该次数后锁定账号，0 表示不限制（0-100）', 'Lock the account after this many consecutive login failures, 0 means unlimited (0-100)',
       2, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'auth.login.max-fail-count');

INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'auth.login.lock-minutes', '15', 'number', 'login', '账号锁定时长（分钟）', 'Account lock minutes',
       '达到失败次数上限后的锁定时长（1-1440）', 'Lock duration after reaching the failure limit (1-1440 minutes)',
       3, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'auth.login.lock-minutes');

INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'auth.password.min-length', '8', 'number', 'login', '密码最小长度', 'Minimum password length',
       '新增、重置、修改密码时的最小长度（6-64）', 'Minimum length for creating, resetting and changing passwords (6-64)',
       4, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'auth.password.min-length');

-- -------------------------------------------------------------------
-- 在线用户菜单与强制下线按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '在线用户', 'Online users', 'menu.online', 2, 'system/online', 'online:list', 'activity', 95, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'online:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '强制下线', 'Force logout', NULL, 3, NULL, 'online:kickout', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/online'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'online:kickout');

-- -------------------------------------------------------------------
-- 用户导入导出按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导出用户', 'Export users', NULL, 3, NULL, 'user:export', NULL, 6, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/user'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'user:export');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导入用户', 'Import users', NULL, 3, NULL, 'user:import', NULL, 7, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/user'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'user:import');

-- -------------------------------------------------------------------
-- 角色导入导出按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导出角色', 'Export roles', NULL, 3, NULL, 'role:export', NULL, 5, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/role'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'role:export');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导入角色', 'Import roles', NULL, 3, NULL, 'role:import', NULL, 6, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/role'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'role:import');

-- -------------------------------------------------------------------
-- 字典导入导出按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导出字典', 'Export dictionaries', NULL, 3, NULL, 'dict:export', NULL, 4, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/dict'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:export');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导入字典', 'Import dictionaries', NULL, 3, NULL, 'dict:import', NULL, 5, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/dict'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:import');

-- -------------------------------------------------------------------
-- admin 角色授予新增菜单与按钮权限
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND (m.`permission` LIKE 'online:%'
    OR m.`permission` IN ('user:export', 'user:import', 'role:export', 'role:import', 'dict:export', 'dict:import'));

-- -------------------------------------------------------------------
-- 操作日志类型补充导入（7）
-- -------------------------------------------------------------------
ALTER TABLE `sys_oper_log`
    MODIFY COLUMN `oper_type` TINYINT DEFAULT NULL COMMENT '操作类型：1-新增，2-修改，3-删除，4-授权，5-导出，6-其他，7-导入';
