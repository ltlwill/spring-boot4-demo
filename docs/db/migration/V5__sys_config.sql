-- ===================================================================
-- V5 系统参数（仅本项目 adm_db）
-- 1) sys_config：系统参数（配置键唯一）
-- 2) 初始化操作日志、登录日志运行时开关
-- 3) 系统管理下的系统设置菜单与按钮权限，并授予 admin 角色
-- 幂等：建表使用 IF NOT EXISTS，种子与菜单先判重。
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_config`
(
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `config_key`      VARCHAR(128) NOT NULL COMMENT '配置键（唯一）',
    `config_value`    VARCHAR(500) NOT NULL COMMENT '配置值',
    `value_type`      VARCHAR(16)  NOT NULL DEFAULT 'string' COMMENT '值类型：string、boolean、number',
    `config_group`    VARCHAR(64)  NOT NULL COMMENT '配置分组',
    `config_name`     VARCHAR(64)  NOT NULL COMMENT '中文名称',
    `config_name_en`  VARCHAR(64)           DEFAULT NULL COMMENT '英文名称',
    `description`     VARCHAR(255)          DEFAULT NULL COMMENT '中文说明',
    `description_en`  VARCHAR(255)          DEFAULT NULL COMMENT '英文说明',
    `sort_order`      INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `update_by`       BIGINT                DEFAULT NULL COMMENT '最后修改人用户 ID',
    `create_time`     DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time`     DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_config_key` (`config_key`),
    KEY `idx_sys_config_group` (`config_group`, `sort_order`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统参数';

-- -------------------------------------------------------------------
-- 初始化审计日志运行时开关
-- -------------------------------------------------------------------
INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'audit.oper-log.enabled', 'true', 'boolean', 'audit', '操作日志开关', 'Operation log switch',
       '是否记录后台操作日志，修改后立即生效，无需重启', 'Whether to record admin operation logs; takes effect immediately without restart',
       1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'audit.oper-log.enabled');

INSERT INTO `sys_config`
(`config_key`, `config_value`, `value_type`, `config_group`, `config_name`, `config_name_en`,
 `description`, `description_en`, `sort_order`, `create_time`, `update_time`)
SELECT 'audit.login-log.enabled', 'true', 'boolean', 'audit', '登录日志开关', 'Login log switch',
       '是否记录账号登录、退出与失败事件，修改后立即生效，无需重启', 'Whether to record sign-in, sign-out and failed login events; takes effect immediately without restart',
       2, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'audit.login-log.enabled');

-- -------------------------------------------------------------------
-- 系统设置菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '系统设置', 'System Settings', 'menu.sysConfig', 2, 'system/config', 'config:list', 'wrench', 90, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'config:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '修改系统设置', 'Edit system settings', NULL, 3, NULL, 'config:edit', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/config'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'config:edit');

-- -------------------------------------------------------------------
-- admin 角色授予系统设置菜单与按钮
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND m.`permission` LIKE 'config:%';
