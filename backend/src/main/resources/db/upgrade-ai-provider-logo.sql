-- ===================================================================
-- AI 供应商 Logo 地址字段（仅执行于本项目的 adm_db，执行一次）
-- 模型配置页填写供应商 Logo 地址，AI 对话页模型选择器显示供应商图标；
-- 未配置或图片加载失败时前端回退为供应商名称首字母头像。
-- 重复执行安全：仅当列不存在时才新增。
-- ===================================================================

SET @column_exists := (
    SELECT COUNT(*)
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'ai_provider'
      AND `COLUMN_NAME` = 'logo_url'
);

SET @ddl := IF(@column_exists = 0,
    'ALTER TABLE `ai_provider` ADD COLUMN `logo_url` VARCHAR(255) NULL COMMENT ''供应商 Logo 地址'' AFTER `provider_name`',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
