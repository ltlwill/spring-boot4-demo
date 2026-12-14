-- ===================================================================
-- 文件管理升级脚本（仅执行于本项目的 adm_db，可重复执行）
-- 1) 新建 sys_file（物理文件落盘，库中仅保存相对存储键）
-- 2) 系统管理下新增「文件管理」菜单与按钮权限
--    file:list / file:upload / file:update / file:delete / file:download
-- 3) 授予内置 admin 角色
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_file`
(
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名（用户可见，可重命名）',
    `storage_key`   VARCHAR(255) NOT NULL COMMENT '存储键：yyyy/MM/uuid.ext，相对 file.base-path',
    `content_type`  VARCHAR(128)          DEFAULT NULL COMMENT 'MIME 类型',
    `ext`           VARCHAR(16)           DEFAULT NULL COMMENT '扩展名（小写，不含点）',
    `size`          BIGINT       NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `biz_type`      VARCHAR(64)           DEFAULT NULL COMMENT '业务类型（通用附件关联）',
    `biz_id`        VARCHAR(64)           DEFAULT NULL COMMENT '业务 ID（通用附件关联）',
    `uploader_id`   BIGINT                DEFAULT NULL COMMENT '上传人用户 ID',
    `remark`        VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    `deleted`       BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID',
    `create_time`   DATETIME              DEFAULT NULL,
    `update_time`   DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_file_biz` (`biz_type`, `biz_id`),
    KEY `idx_file_uploader` (`uploader_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='文件元数据';

-- 页面菜单：文件管理
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '文件管理', 'Files', 'menu.file', 2, 'system/file', 'file:list', 'folder', 50, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'file:list');

-- 按钮权限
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

-- 授予内置 admin 角色
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND m.`permission` IN ('file:list', 'file:upload', 'file:update', 'file:delete', 'file:download');
