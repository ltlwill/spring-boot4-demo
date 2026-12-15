-- ===================================================================
-- V2 基础数据（幂等，可安全用于空库与已有库）
-- 1) 内置管理员账号 admin / 123456（BCrypt）与内置 admin 角色
-- 2) 内置菜单、按钮权限与数据字典
-- 3) 将全部内置菜单授予 admin 角色
-- 所有写入均先判重，不覆盖已有业务数据。
-- ===================================================================

-- -------------------------------------------------------------------
-- 内置账号与角色
-- -------------------------------------------------------------------
INSERT INTO `sys_user` (`id`, `username`, `nickname`, `password`, `status`, `create_time`, `update_time`)
SELECT 1, 'admin', '超级管理员', '$2a$10$Ng2pngewmvGwaQSb8vQHk.D.uYj8ROXm4pBaeKAJkckI7hrycXhvS', 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_user` WHERE `username` = 'admin');

INSERT INTO `sys_role` (`role_name`, `role_code`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT '超级管理员', 'admin', 1, 0, '内置角色，不可修改或删除', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_role` WHERE `role_code` = 'admin' AND `deleted` = 0);

INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`id`, r.`id`
FROM `sys_user` u
         JOIN `sys_role` r ON r.`role_code` = 'admin' AND r.`deleted` = 0
WHERE u.`username` = 'admin'
  AND u.`deleted` = 0;

-- -------------------------------------------------------------------
-- 内置菜单（固定 ID，保证父子层级稳定；已存在则忽略）
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_menu`
(`id`, `parent_id`, `menu_name`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
VALUES (1, 0, '首页', 'menu.dashboard', 2, 'dashboard', NULL, 'home', 0, 1, 1, 1, NOW(), NOW()),
       (2, 0, '系统管理', 'menu.system', 1, NULL, NULL, 'settings', 10, 1, 1, 1, NOW(), NOW()),
       (3, 2, '用户管理', 'menu.users', 2, 'system/user', 'user:list', 'users', 10, 1, 1, 1, NOW(), NOW()),
       (4, 3, '新增用户', NULL, 3, NULL, 'user:add', NULL, 1, 1, 1, 1, NOW(), NOW()),
       (5, 3, '编辑用户', NULL, 3, NULL, 'user:update', NULL, 2, 1, 1, 1, NOW(), NOW()),
       (6, 3, '删除用户', NULL, 3, NULL, 'user:delete', NULL, 3, 1, 1, 1, NOW(), NOW()),
       (7, 3, '分配角色', NULL, 3, NULL, 'user:assign-role', NULL, 4, 1, 1, 1, NOW(), NOW()),
       (8, 2, '角色管理', 'menu.roles', 2, 'system/role', 'role:list', 'shield-check', 20, 1, 1, 1, NOW(), NOW()),
       (9, 8, '新增角色', NULL, 3, NULL, 'role:add', NULL, 1, 1, 1, 1, NOW(), NOW()),
       (10, 8, '编辑角色', NULL, 3, NULL, 'role:update', NULL, 2, 1, 1, 1, NOW(), NOW()),
       (11, 8, '删除角色', NULL, 3, NULL, 'role:delete', NULL, 3, 1, 1, 1, NOW(), NOW()),
       (12, 8, '权限授权', NULL, 3, NULL, 'role:grant', NULL, 4, 1, 1, 1, NOW(), NOW()),
       (13, 2, '菜单管理', 'menu.menus', 2, 'system/menu', 'menu:list', 'menu', 30, 1, 1, 1, NOW(), NOW()),
       (14, 13, '新增菜单', NULL, 3, NULL, 'menu:add', NULL, 1, 1, 1, 1, NOW(), NOW()),
       (15, 13, '编辑菜单', NULL, 3, NULL, 'menu:update', NULL, 2, 1, 1, 1, NOW(), NOW()),
       (16, 13, '删除菜单', NULL, 3, NULL, 'menu:delete', NULL, 3, 1, 1, 1, NOW(), NOW()),
       (17, 3, '重置密码', NULL, 3, NULL, 'user:reset-password', NULL, 5, 1, 1, 1, NOW(), NOW());

-- -------------------------------------------------------------------
-- 数据字典菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '数据字典', 'Dictionaries', 'menu.dict', 2, 'system/dict', 'dict:list', 'book-open', 40, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '新增字典', 'Add dictionary', NULL, 3, NULL, 'dict:add', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/dict'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:add');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '编辑字典', 'Edit dictionary', NULL, 3, NULL, 'dict:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/dict'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '删除字典', 'Delete dictionary', NULL, 3, NULL, 'dict:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/dict'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:delete');

-- -------------------------------------------------------------------
-- 文件管理菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '文件管理', 'Files', 'menu.file', 2, 'system/file', 'file:list', 'folder', 50, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '上传文件', 'Upload file', NULL, 3, NULL, 'file:upload', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/file'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:upload');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '编辑文件', 'Edit file', NULL, 3, NULL, 'file:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/file'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '删除文件', 'Delete file', NULL, 3, NULL, 'file:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/file'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT d.`id`, '下载文件', 'Download file', NULL, 3, NULL, 'file:download', NULL, 4, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` d
WHERE d.`route_path` = 'system/file'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:download');

-- -------------------------------------------------------------------
-- AI 助手目录、页面与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 0, 'AI 助手', 'AI Assistant', 'menu.ai', 1, NULL, NULL, 'bot', 50, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `i18n_key` = 'menu.ai');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, 'AI 对话', 'AI Chat', 'menu.aiChat', 2, 'ai/chat', 'ai:chat', 'message-square', 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`i18n_key` = 'menu.ai'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:chat');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '模型配置', 'Model Providers', 'menu.aiProvider', 2, 'ai/provider', 'ai:provider:list', 'cpu', 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`i18n_key` = 'menu.ai'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '新增供应商', 'Add provider', NULL, 3, NULL, 'ai:provider:add', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:add');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '编辑供应商', 'Edit provider', NULL, 3, NULL, 'ai:provider:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '删除供应商', 'Delete provider', NULL, 3, NULL, 'ai:provider:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '测试连接', 'Test connection', NULL, 3, NULL, 'ai:provider:test', NULL, 4, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:test');

-- -------------------------------------------------------------------
-- 内置数据字典
-- -------------------------------------------------------------------
INSERT INTO `sys_dict_type` (`dict_code`, `dict_name`, `dict_name_en`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT 'common_status', '通用状态', 'Common status', 1, 0, '启用 / 禁用状态', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code` = 'common_status' AND `deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '1', '启用', 'Enabled', 'success', 1, 1, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_status' AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '1' AND i.`deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '0', '禁用', 'Disabled', 'default', 1, 2, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_status' AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '0' AND i.`deleted` = 0);

INSERT INTO `sys_dict_type` (`dict_code`, `dict_name`, `dict_name_en`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT 'common_gender', '性别', 'Gender', 1, 0, '用户性别', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code` = 'common_gender' AND `deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '0', '未知', 'Unknown', 'default', 1, 1, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_gender' AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '0' AND i.`deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '1', '男', 'Male', 'info', 1, 2, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_gender' AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '1' AND i.`deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '2', '女', 'Female', 'error', 1, 3, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_gender' AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '2' AND i.`deleted` = 0);

-- -------------------------------------------------------------------
-- 内置 admin 角色授予全部菜单
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0;
