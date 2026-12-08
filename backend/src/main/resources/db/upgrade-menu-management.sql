-- ===================================================================
-- 菜单管理升级脚本（仅执行于本题目的 adm_db）
-- 1) 新建 sys_menu / sys_role_menu
-- 2) 写入内置菜单与按钮权限
-- 3) 将 sys_role_permission 授权迁移为菜单授权
-- 4) 删除旧表 sys_role_permission
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_menu`
(
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `parent_id`   BIGINT      NOT NULL DEFAULT 0 COMMENT '父级 ID，0 为根节点',
    `menu_name`   VARCHAR(64) NOT NULL COMMENT '菜单名称',
    `i18n_key`    VARCHAR(64)          DEFAULT NULL COMMENT '前端国际化键，为空时直接显示名称',
    `menu_type`   TINYINT     NOT NULL COMMENT '类型：1-目录，2-菜单，3-按钮',
    `route_path`  VARCHAR(128)         DEFAULT NULL COMMENT '路由路径（菜单必填，如 system/user）',
    `permission`  VARCHAR(64)          DEFAULT NULL COMMENT '权限码（按钮必填，如 user:add）',
    `icon`        VARCHAR(32)          DEFAULT NULL COMMENT '图标标识',
    `sort_order`  INT         NOT NULL DEFAULT 0 COMMENT '排序',
    `visible`     TINYINT     NOT NULL DEFAULT 1 COMMENT '侧边栏是否显示：1-显示，0-隐藏',
    `status`      TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `builtin`     TINYINT     NOT NULL DEFAULT 0 COMMENT '内置菜单：1-内置，禁止删除及修改类型/层级/路由/权限码',
    `create_time` DATETIME             DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME             DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_menu_permission` (`permission`),
    UNIQUE KEY `uk_menu_route` (`route_path`),
    KEY `idx_menu_parent` (`parent_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统菜单';

CREATE TABLE IF NOT EXISTS `sys_role_menu`
(
    `role_id` BIGINT NOT NULL,
    `menu_id` BIGINT NOT NULL,
    PRIMARY KEY (`role_id`, `menu_id`),
    KEY `idx_role_menu_menu` (`menu_id`),
    CONSTRAINT `fk_role_menu_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_role_menu_menu` FOREIGN KEY (`menu_id`) REFERENCES `sys_menu` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='角色菜单关联';

-- 内置菜单：首页固定展示，不参与授权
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
       (16, 13, '删除菜单', NULL, 3, NULL, 'menu:delete', NULL, 3, 1, 1, 1, NOW(), NOW());

-- 旧权限授权迁移到菜单授权（仅当旧表仍存在时执行）
SET @has_old := (SELECT COUNT(*)
                 FROM information_schema.tables
                 WHERE table_schema = DATABASE()
                   AND table_name = 'sys_role_permission');
SET @migrate_sql := IF(@has_old > 0,
                       'INSERT IGNORE INTO sys_role_menu (role_id, menu_id) SELECT rp.role_id, m.id FROM sys_role_permission rp JOIN sys_menu m ON m.permission = rp.permission',
                       'DO 0');
PREPARE migrate_stmt FROM @migrate_sql;
EXECUTE migrate_stmt;
DEALLOCATE PREPARE migrate_stmt;

-- 补齐上级节点（目录 → 菜单 → 按钮，最多重复 3 次覆盖现有层级）
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT rm.`role_id`, m.`parent_id`
FROM `sys_role_menu` rm
         JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
WHERE m.`parent_id` > 0;
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT rm.`role_id`, m.`parent_id`
FROM `sys_role_menu` rm
         JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
WHERE m.`parent_id` > 0;
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT rm.`role_id`, m.`parent_id`
FROM `sys_role_menu` rm
         JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
WHERE m.`parent_id` > 0;

-- 超级管理员保留全量菜单（代码层仍以 admin 角色全量兜底）
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0;

DROP TABLE IF EXISTS `sys_role_permission`;
