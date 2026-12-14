-- ===================================================================
-- 升级脚本：sys_user 增加企业微信绑定字段（MySQL 8.x）
-- 适用于已按旧版 schema-mysql.sql 建库的环境，执行一次即可。
-- ===================================================================
ALTER TABLE `sys_user`
    ADD COLUMN `wecom_user_id` VARCHAR(64) DEFAULT NULL COMMENT '企业微信成员 UserId（扫码登录绑定）' AFTER `password`,
    ADD UNIQUE KEY `uk_wecom_user_id` (`wecom_user_id`);
