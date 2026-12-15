-- ===================================================================
-- 用户密码管理升级脚本（仅执行于本题目的 adm_db，可重复执行）
-- 1) 将 admin 演示账号的明文密码 123456 升级为 BCrypt
-- 2) 新增按钮权限 user:reset-password（重置用户密码）
-- 3) 将该权限授予内置 admin 角色
-- ===================================================================

-- 仅当仍是明文 123456 时替换，已加密的密码不会被覆盖
UPDATE `sys_user`
SET `password` = '$2a$10$Ng2pngewmvGwaQSb8vQHk.D.uYj8ROXm4pBaeKAJkckI7hrycXhvS'
WHERE `id` = 1 AND `username` = 'admin' AND `password` = '123456';

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 3, '重置密码', 3, NULL, 'user:reset-password', NULL, 5, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'user:reset-password');

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND m.`permission` = 'user:reset-password';
