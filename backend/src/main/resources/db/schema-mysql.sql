-- ===================================================================
-- 演示用建表脚本（MySQL 8.x）
-- 其他数据库请根据实际语法调整
-- ===================================================================
CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `username`    VARCHAR(64)  NOT NULL COMMENT '用户名',
    `nickname`    VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    `password`    VARCHAR(128)          DEFAULT NULL COMMENT '密码（加密存储）',
    `wecom_user_id` VARCHAR(64)         DEFAULT NULL COMMENT '企业微信成员 UserId（扫码登录绑定）',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `version`     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
    `create_time` DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_wecom_user_id` (`wecom_user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

-- 演示数据（密码为明文 123456，实际项目请存储加密后的值）
INSERT INTO `sys_user` (`id`, `username`, `nickname`, `password`, `status`, `create_time`, `update_time`)
VALUES (1, 'admin', '超级管理员', '123456', 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);
