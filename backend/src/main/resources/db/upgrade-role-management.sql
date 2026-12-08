-- 执行前确认 id=1、username=admin 的用户存在且启用；仅给该内置账号初始化管理员角色。
-- 不为其他存量用户自动授权；本脚本可重复执行，不重置自定义角色或已有授权。
CREATE TABLE IF NOT EXISTS `sys_role` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `role_name` VARCHAR(64) NOT NULL,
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

CREATE TABLE IF NOT EXISTS `sys_role_permission` (
    `role_id` BIGINT NOT NULL,
    `permission` VARCHAR(64) NOT NULL,
    PRIMARY KEY (`role_id`, `permission`),
    CONSTRAINT `fk_role_permission_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '角色权限关联';

INSERT INTO `sys_role` (`role_name`, `role_code`, `status`, `sort_order`, `remark`, `create_time`, `update_time`)
SELECT '超级管理员', 'admin', 1, 0, '内置角色，不可修改或删除', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_role` WHERE `role_code` = 'admin' AND `deleted` = 0);

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`id`, r.`id` FROM `sys_user` u CROSS JOIN `sys_role` r
WHERE u.`id` = 1 AND u.`username` = 'admin' AND u.`status` = 1 AND u.`deleted` = 0
  AND r.`role_code` = 'admin' AND r.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_user_role` ur WHERE ur.`user_id` = u.`id` AND ur.`role_id` = r.`id`);

INSERT INTO `sys_role_permission` (`role_id`, `permission`)
SELECT r.`id`, p.`permission` FROM `sys_role` r CROSS JOIN (
    SELECT 'user:list' AS `permission` UNION ALL SELECT 'user:add' UNION ALL SELECT 'user:update'
    UNION ALL SELECT 'user:delete' UNION ALL SELECT 'user:assign-role'
    UNION ALL SELECT 'role:list' UNION ALL SELECT 'role:add' UNION ALL SELECT 'role:update'
    UNION ALL SELECT 'role:delete' UNION ALL SELECT 'role:grant'
) p
WHERE r.`role_code` = 'admin' AND r.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sys_role_permission` rp WHERE rp.`role_id` = r.`id` AND rp.`permission` = p.`permission`);
