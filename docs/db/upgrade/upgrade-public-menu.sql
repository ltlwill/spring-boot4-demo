-- ===================================================================
-- 公开菜单（登录可见）字段（仅执行于本项目的 adm_db，执行一次）
-- 页面菜单和外链菜单可设为所有已登录用户可见、可访问；
-- 按钮权限仍需通过角色授权。目录不单独设公开，随公开页面自动显示。
-- 重复执行安全：仅当列不存在时才新增。
-- ===================================================================

SET @column_exists := (
    SELECT COUNT(*)
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'sys_menu'
      AND `COLUMN_NAME` = 'is_public'
);

SET @ddl := IF(@column_exists = 0,
    'ALTER TABLE `sys_menu` ADD COLUMN `is_public` TINYINT NOT NULL DEFAULT 0 COMMENT ''是否登录可见：0-需授权，1-所有登录用户可见'' AFTER `builtin`',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
