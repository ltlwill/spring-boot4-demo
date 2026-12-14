-- ===================================================================
-- 角色英文名升级脚本（仅执行于本题目的 adm_db，执行一次）
-- 为 sys_role 增加英文名称：切换英文时优先显示，未填写则回退中文名称。
-- ===================================================================

ALTER TABLE `sys_role`
    ADD COLUMN `role_name_en` VARCHAR(64) DEFAULT NULL COMMENT '角色英文名称，为空时回退中文名称' AFTER `role_name`;

UPDATE `sys_role`
SET `role_name_en` = 'Administrator'
WHERE `role_code` = 'admin'
  AND `deleted` = 0
  AND `role_name_en` IS NULL;
