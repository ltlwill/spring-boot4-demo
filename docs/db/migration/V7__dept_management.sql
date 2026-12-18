-- ===================================================================
-- V7 部门 / 组织架构（仅本项目 adm_db）
-- 1) 新增 sys_dept 部门表（树形 ancestors 路径、编码唯一、乐观锁、逻辑删除）
-- 2) sys_user 新增可空 dept_id 字段（历史用户默认无部门）
-- 3) 新增部门管理菜单与按钮权限 dept:list/add/update/delete，并授予 admin
-- 幂等：建表 IF NOT EXISTS，加列前检查，菜单先判重，授权使用 INSERT IGNORE。
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_dept`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `parent_id`    BIGINT       NOT NULL DEFAULT 0 COMMENT '上级部门 ID，0 表示根部门',
    `dept_code`    VARCHAR(64)  NOT NULL COMMENT '部门编码（忽略大小写唯一）',
    `dept_name`    VARCHAR(64)  NOT NULL COMMENT '部门名称',
    `dept_name_en` VARCHAR(64)           DEFAULT NULL COMMENT '部门英文名称',
    `ancestors`    VARCHAR(500) NOT NULL DEFAULT '' COMMENT '祖级路径，如 0,1,3,',
    `sort_order`   INT          NOT NULL DEFAULT 0 COMMENT '排序号，升序',
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `remark`       VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    `version`      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `deleted`      BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`  DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time`  DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dept_code_deleted` (`dept_code`, `deleted`),
    KEY `idx_dept_parent` (`parent_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统部门表';

SET @column_exists := (
    SELECT COUNT(*)
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'sys_user'
      AND `COLUMN_NAME` = 'dept_id'
);

SET @ddl := IF(@column_exists = 0,
    'ALTER TABLE `sys_user` ADD COLUMN `dept_id` BIGINT DEFAULT NULL COMMENT ''所属部门 ID'' AFTER `wecom_user_id`',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- -------------------------------------------------------------------
-- 部门管理菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '部门管理', 'Departments', 'menu.dept', 2, 'system/dept', 'dept:list', 'building-2', 15, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dept:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '新增部门', 'Add department', NULL, 3, NULL, 'dept:add', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/dept'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dept:add');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '编辑部门', 'Edit department', NULL, 3, NULL, 'dept:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/dept'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dept:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '删除部门', 'Delete department', NULL, 3, NULL, 'dept:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/dept'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dept:delete');

-- -------------------------------------------------------------------
-- admin 角色授予部门管理菜单与按钮权限
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND m.`permission` LIKE 'dept:%';
