-- ===================================================================
-- 【已废弃，仅作历史参考】新环境请勿再执行本文件。
-- 数据库初始化已改为 Flyway：启动服务自动执行 docs/db/migration/V1、V2。
-- 本文件停留在 2026-12-09，缺少 sys_file、AI 模块等后续结构。
-- ===================================================================
-- ===================================================================
-- 演示用建表脚本（MySQL 8.x）
-- 其他数据库请根据实际语法调整
-- ===================================================================
CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `username`    VARCHAR(64)  NOT NULL COMMENT '用户名',
    `nickname`    VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    `phone`       VARCHAR(32)           DEFAULT NULL COMMENT '手机号',
    `gender`      TINYINT      NOT NULL DEFAULT 0 COMMENT '性别：0-未知，1-男，2-女',
    `email`       VARCHAR(128)          DEFAULT NULL COMMENT '邮箱',
    `remark`      VARCHAR(200)          DEFAULT NULL COMMENT '备注',
    `password`    VARCHAR(128)          DEFAULT NULL COMMENT '密码（加密存储）',
    `wecom_user_id` VARCHAR(64)         DEFAULT NULL COMMENT '企业微信成员 UserId（扫码登录绑定）',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `version`     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
    `create_time` DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_phone` (`phone`),
    UNIQUE KEY `uk_wecom_user_id` (`wecom_user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

-- 演示数据（密码为 123456 的 BCrypt 哈希，登录后请及时修改）
INSERT INTO `sys_user` (`id`, `username`, `nickname`, `password`, `status`, `create_time`, `update_time`)
VALUES (1, 'admin', '超级管理员', '$2a$10$Ng2pngewmvGwaQSb8vQHk.D.uYj8ROXm4pBaeKAJkckI7hrycXhvS', 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);

CREATE TABLE IF NOT EXISTS `sys_role` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `role_name` VARCHAR(64) NOT NULL,
    `role_name_en` VARCHAR(64) DEFAULT NULL COMMENT '角色英文名称，为空时回退中文名称',
    `role_code` VARCHAR(64) NOT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `sort_order` INT NOT NULL DEFAULT 0,
    `remark` VARCHAR(255) NOT NULL DEFAULT '',
    `version` INT NOT NULL DEFAULT 0,
    `deleted` BIGINT NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_code_deleted` (`role_code`, `deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统角色';

CREATE TABLE IF NOT EXISTS `sys_user_role` (
    `user_id` BIGINT NOT NULL,
    `role_id` BIGINT NOT NULL,
    PRIMARY KEY (`user_id`, `role_id`),
    KEY `idx_user_role_role` (`role_id`),
    CONSTRAINT `fk_user_role_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_user_role_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户角色关联';

CREATE TABLE IF NOT EXISTS `sys_menu` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `parent_id` BIGINT NOT NULL DEFAULT 0,
    `menu_name` VARCHAR(64) NOT NULL,
    `menu_name_en` VARCHAR(64) DEFAULT NULL COMMENT '菜单英文名称，为空时回退中文名称',
    `i18n_key` VARCHAR(64) DEFAULT NULL,
    `menu_type` TINYINT NOT NULL COMMENT '1-目录，2-菜单，3-按钮，4-外链',
    `route_path` VARCHAR(255) DEFAULT NULL,
    `permission` VARCHAR(64) DEFAULT NULL,
    `icon` VARCHAR(32) DEFAULT NULL,
    `sort_order` INT NOT NULL DEFAULT 0,
    `visible` TINYINT NOT NULL DEFAULT 1,
    `status` TINYINT NOT NULL DEFAULT 1,
    `builtin` TINYINT NOT NULL DEFAULT 0,
    `is_public` TINYINT NOT NULL DEFAULT 0 COMMENT '是否登录可见：0-需授权，1-所有登录用户可见',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_menu_permission` (`permission`),
    UNIQUE KEY `uk_menu_route` (`route_path`),
    KEY `idx_menu_parent` (`parent_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统菜单';

CREATE TABLE IF NOT EXISTS `sys_role_menu` (
    `role_id` BIGINT NOT NULL,
    `menu_id` BIGINT NOT NULL,
    PRIMARY KEY (`role_id`, `menu_id`),
    KEY `idx_role_menu_menu` (`menu_id`),
    CONSTRAINT `fk_role_menu_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_role_menu_menu` FOREIGN KEY (`menu_id`) REFERENCES `sys_menu` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '角色菜单关联';

INSERT INTO `sys_role` (`role_name`, `role_name_en`, `role_code`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT '超级管理员', 'Administrator', 'admin', 1, 0, '内置角色，不可修改或删除', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_role` WHERE `role_code` = 'admin' AND `deleted` = 0);

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`id`, r.`id` FROM `sys_user` u CROSS JOIN `sys_role` r
WHERE u.`id` = 1 AND u.`username` = 'admin' AND u.`status` = 1 AND u.`deleted` = 0
  AND r.`role_code` = 'admin' AND r.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_user_role` ur WHERE ur.`user_id` = u.`id` AND ur.`role_id` = r.`id`);

INSERT INTO `sys_menu`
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
       (17, 3, '重置密码', NULL, 3, NULL, 'user:reset-password', NULL, 5, 1, 1, 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE `menu_name` = VALUES(`menu_name`), `permission` = VALUES(`permission`),
                        `route_path` = VALUES(`route_path`);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id` FROM `sys_role` r CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin' AND r.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id`);

-- -------------------------------------------------------------------
-- 数据字典
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_dict_type` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `dict_code` VARCHAR(64) NOT NULL COMMENT '字典编码，全局唯一',
    `dict_name` VARCHAR(64) NOT NULL,
    `dict_name_en` VARCHAR(64) DEFAULT NULL COMMENT '字典英文名称，为空时回退中文名称',
    `status` TINYINT NOT NULL DEFAULT 1,
    `sort_order` INT NOT NULL DEFAULT 0,
    `remark` VARCHAR(255) NOT NULL DEFAULT '',
    `deleted` BIGINT NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_type_code` (`dict_code`, `deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '字典类型';

CREATE TABLE IF NOT EXISTS `sys_dict_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `dict_id` BIGINT NOT NULL,
    `item_value` VARCHAR(64) NOT NULL,
    `item_label` VARCHAR(64) NOT NULL,
    `item_label_en` VARCHAR(64) DEFAULT NULL,
    `tag_type` VARCHAR(16) DEFAULT NULL COMMENT '标签样式：default/success/warning/error/info',
    `status` TINYINT NOT NULL DEFAULT 1,
    `sort_order` INT NOT NULL DEFAULT 0,
    `deleted` BIGINT NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用字典值',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_item_value` (`dict_id`, `item_value`, `deleted`),
    KEY `idx_dict_item_dict` (`dict_id`),
    CONSTRAINT `fk_dict_item_type` FOREIGN KEY (`dict_id`) REFERENCES `sys_dict_type` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '字典项';

-- 数据字典菜单与按钮权限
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

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id` FROM `sys_role` r CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin' AND r.`deleted` = 0
  AND m.`permission` IN ('dict:list', 'dict:add', 'dict:update', 'dict:delete')
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id`);

-- 演示字典：通用状态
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

-- 演示字典：用户性别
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
-- 审计日志（操作日志 / 登录日志）
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_oper_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT DEFAULT NULL COMMENT '操作人用户 ID',
    `username` VARCHAR(64) DEFAULT NULL COMMENT '操作人账号',
    `module` VARCHAR(64) DEFAULT NULL COMMENT '业务模块',
    `action` VARCHAR(64) DEFAULT NULL COMMENT '操作动作',
    `oper_type` TINYINT DEFAULT NULL COMMENT '操作类型：1-新增，2-修改，3-删除，4-授权，5-导出，6-其他',
    `method` VARCHAR(255) DEFAULT NULL COMMENT '后端方法（类名.方法名）',
    `request_method` VARCHAR(10) DEFAULT NULL COMMENT 'HTTP 请求方式',
    `request_url` VARCHAR(500) DEFAULT NULL COMMENT '请求路径（仅 URI 路径）',
    `request_params` TEXT DEFAULT NULL COMMENT '请求参数（已脱敏、截断）',
    `status` TINYINT DEFAULT NULL COMMENT '执行结果：1-成功，0-失败',
    `response_message` VARCHAR(500) DEFAULT NULL COMMENT '结果说明',
    `error_message` VARCHAR(1000) DEFAULT NULL COMMENT '错误信息（简短业务消息）',
    `client_ip` VARCHAR(64) DEFAULT NULL COMMENT '客户端 IP',
    `user_agent` VARCHAR(500) DEFAULT NULL COMMENT 'User-Agent',
    `duration_ms` BIGINT DEFAULT NULL COMMENT '耗时（毫秒）',
    `oper_time` DATETIME DEFAULT NULL COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_oper_log_time` (`oper_time`),
    KEY `idx_oper_log_user` (`user_id`),
    KEY `idx_oper_log_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '操作日志';

CREATE TABLE IF NOT EXISTS `sys_login_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT DEFAULT NULL COMMENT '用户 ID（登录失败时可能为空）',
    `username` VARCHAR(64) DEFAULT NULL COMMENT '账号',
    `event_type` TINYINT DEFAULT NULL COMMENT '事件类型：1-登录，2-退出',
    `auth_type` TINYINT DEFAULT NULL COMMENT '认证方式：1-账号密码，2-企业微信，3-会话',
    `status` TINYINT DEFAULT NULL COMMENT '结果：1-成功，0-失败',
    `message` VARCHAR(500) DEFAULT NULL COMMENT '说明（已脱敏、截断）',
    `client_ip` VARCHAR(64) DEFAULT NULL COMMENT '客户端 IP',
    `user_agent` VARCHAR(500) DEFAULT NULL COMMENT 'User-Agent',
    `login_time` DATETIME DEFAULT NULL COMMENT '事件时间',
    PRIMARY KEY (`id`),
    KEY `idx_login_log_time` (`login_time`),
    KEY `idx_login_log_user` (`user_id`),
    KEY `idx_login_log_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '登录日志';
