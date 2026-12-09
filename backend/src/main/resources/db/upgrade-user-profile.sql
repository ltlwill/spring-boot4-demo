-- ===================================================================
-- 升级脚本：sys_user 增加个人资料字段（MySQL 8.x）
-- 适用于已按旧版 schema-mysql.sql 建库的环境，执行一次即可。
-- 1) 新增手机号（非空唯一，允许多个 NULL）、性别、邮箱、备注
-- 2) 写入性别字典 common_gender（未知 / 男 / 女）
-- ===================================================================
ALTER TABLE `sys_user`
    ADD COLUMN `phone` VARCHAR(32) DEFAULT NULL COMMENT '手机号' AFTER `nickname`,
    ADD COLUMN `gender` TINYINT NOT NULL DEFAULT 0 COMMENT '性别：0-未知，1-男，2-女' AFTER `phone`,
    ADD COLUMN `email` VARCHAR(128) DEFAULT NULL COMMENT '邮箱' AFTER `gender`,
    ADD COLUMN `remark` VARCHAR(200) DEFAULT NULL COMMENT '备注' AFTER `email`,
    ADD UNIQUE KEY `uk_phone` (`phone`);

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
