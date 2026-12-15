-- ===================================================================
-- 数据字典升级脚本（仅执行于本题目的 adm_db，可重复执行）
-- 1) 新建 sys_dict_type / sys_dict_item
-- 2) 系统管理下新增「数据字典」菜单与按钮权限（dict:list/add/update/delete）
-- 3) 授予内置 admin 角色
-- 4) 写入演示字典 common_status（启用 / 禁用）
-- 依赖：sys_menu 已包含 menu_name_en 列（upgrade-menu-name-en.sql）
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_dict_type`
(
    `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `dict_code`    VARCHAR(64) NOT NULL COMMENT '字典编码，全局唯一',
    `dict_name`    VARCHAR(64) NOT NULL COMMENT '字典名称',
    `dict_name_en` VARCHAR(64)          DEFAULT NULL COMMENT '字典英文名称，为空时回退中文名称',
    `status`       TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `sort_order`   INT         NOT NULL DEFAULT 0 COMMENT '排序',
    `remark`       VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    `deleted`      BIGINT      NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`  DATETIME             DEFAULT NULL,
    `update_time`  DATETIME             DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_type_code` (`dict_code`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典类型';

CREATE TABLE IF NOT EXISTS `sys_dict_item`
(
    `id`            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `dict_id`       BIGINT      NOT NULL COMMENT '所属字典类型 ID',
    `item_value`    VARCHAR(64) NOT NULL COMMENT '字典值（存储到业务字段的值）',
    `item_label`    VARCHAR(64) NOT NULL COMMENT '字典标签（中文）',
    `item_label_en` VARCHAR(64)          DEFAULT NULL COMMENT '字典标签（英文）',
    `tag_type`      VARCHAR(16)          DEFAULT NULL COMMENT '标签样式：default/success/warning/error/info',
    `status`        TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `sort_order`    INT         NOT NULL DEFAULT 0 COMMENT '排序',
    `deleted`       BIGINT      NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用字典值',
    `create_time`   DATETIME             DEFAULT NULL,
    `update_time`   DATETIME             DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_item_value` (`dict_id`, `item_value`, `deleted`),
    KEY `idx_dict_item_dict` (`dict_id`),
    CONSTRAINT `fk_dict_item_type` FOREIGN KEY (`dict_id`) REFERENCES `sys_dict_type` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典项';

-- 页面菜单：数据字典
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '数据字典', 'Dictionaries', 'menu.dict', 2, 'system/dict', 'dict:list', 'book-open', 40, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'dict:list');

-- 按钮权限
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

-- 授予内置 admin 角色
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND m.`permission` IN ('dict:list', 'dict:add', 'dict:update', 'dict:delete');

-- 演示字典：通用状态
INSERT INTO `sys_dict_type` (`dict_code`, `dict_name`, `dict_name_en`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT 'common_status', '通用状态', 'Common status', 1, 0, '启用 / 禁用状态', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code` = 'common_status' AND `deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '1', '启用', 'Enabled', 'success', 1, 1, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_status'
  AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '1' AND i.`deleted` = 0);

INSERT INTO `sys_dict_item` (`dict_id`, `item_value`, `item_label`, `item_label_en`, `tag_type`, `status`, `sort_order`, `create_time`, `update_time`)
SELECT t.`id`, '0', '禁用', 'Disabled', 'default', 1, 2, NOW(), NOW()
FROM `sys_dict_type` t
WHERE t.`dict_code` = 'common_status'
  AND t.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_dict_item` i
                  WHERE i.`dict_id` = t.`id` AND i.`item_value` = '0' AND i.`deleted` = 0);
