-- ===================================================================
-- 操作日志 / 登录日志（仅本项目 adm_db）
-- 1) sys_oper_log：操作日志
-- 2) sys_login_log：登录日志
-- 3) 系统管理下的操作日志、登录日志菜单与按钮权限，并授予 admin 角色
-- 幂等：建表使用 IF NOT EXISTS，菜单种子先判重。
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_oper_log`
(
    `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `user_id`          BIGINT                DEFAULT NULL COMMENT '操作人用户 ID',
    `username`         VARCHAR(64)           DEFAULT NULL COMMENT '操作人账号',
    `module`           VARCHAR(64)           DEFAULT NULL COMMENT '业务模块',
    `action`           VARCHAR(64)           DEFAULT NULL COMMENT '操作动作',
    `oper_type`        TINYINT               DEFAULT NULL COMMENT '操作类型：1-新增，2-修改，3-删除，4-授权，5-导出，6-其他',
    `method`           VARCHAR(255)          DEFAULT NULL COMMENT '后端方法（类名.方法名）',
    `request_method`   VARCHAR(10)           DEFAULT NULL COMMENT 'HTTP 请求方式',
    `request_url`      VARCHAR(500)          DEFAULT NULL COMMENT '请求路径（仅 URI 路径）',
    `request_params`   TEXT                  DEFAULT NULL COMMENT '请求参数（已脱敏、截断）',
    `status`           TINYINT               DEFAULT NULL COMMENT '执行结果：1-成功，0-失败',
    `response_message` VARCHAR(500)          DEFAULT NULL COMMENT '结果说明',
    `error_message`    VARCHAR(1000)         DEFAULT NULL COMMENT '错误信息（简短业务消息）',
    `client_ip`        VARCHAR(64)           DEFAULT NULL COMMENT '客户端 IP',
    `user_agent`       VARCHAR(500)          DEFAULT NULL COMMENT 'User-Agent',
    `duration_ms`      BIGINT                DEFAULT NULL COMMENT '耗时（毫秒）',
    `oper_time`        DATETIME              DEFAULT NULL COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_oper_log_time` (`oper_time`),
    KEY `idx_oper_log_user` (`user_id`),
    KEY `idx_oper_log_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='操作日志';

CREATE TABLE IF NOT EXISTS `sys_login_log`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `user_id`     BIGINT                DEFAULT NULL COMMENT '用户 ID（登录失败时可能为空）',
    `username`    VARCHAR(64)           DEFAULT NULL COMMENT '账号',
    `event_type`  TINYINT               DEFAULT NULL COMMENT '事件类型：1-登录，2-退出',
    `auth_type`   TINYINT               DEFAULT NULL COMMENT '认证方式：1-账号密码，2-企业微信，3-会话',
    `status`      TINYINT               DEFAULT NULL COMMENT '结果：1-成功，0-失败',
    `message`     VARCHAR(500)          DEFAULT NULL COMMENT '说明（已脱敏、截断）',
    `client_ip`   VARCHAR(64)           DEFAULT NULL COMMENT '客户端 IP',
    `user_agent`  VARCHAR(500)          DEFAULT NULL COMMENT 'User-Agent',
    `login_time`  DATETIME              DEFAULT NULL COMMENT '事件时间',
    PRIMARY KEY (`id`),
    KEY `idx_login_log_time` (`login_time`),
    KEY `idx_login_log_user` (`user_id`),
    KEY `idx_login_log_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='登录日志';

-- -------------------------------------------------------------------
-- 操作日志、登录日志菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '操作日志', 'Operation Logs', 'menu.operLog', 2, 'system/oper-log', 'oper-log:list', 'history', 70, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'oper-log:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '删除操作日志', 'Delete operation log', NULL, 3, NULL, 'oper-log:delete', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/oper-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'oper-log:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '清理操作日志', 'Clean operation logs', NULL, 3, NULL, 'oper-log:clean', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/oper-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'oper-log:clean');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导出操作日志', 'Export operation logs', NULL, 3, NULL, 'oper-log:export', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/oper-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'oper-log:export');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '登录日志', 'Login Logs', 'menu.loginLog', 2, 'system/login-log', 'login-log:list', 'clipboard-list', 80, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'login-log:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '删除登录日志', 'Delete login log', NULL, 3, NULL, 'login-log:delete', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/login-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'login-log:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '清理登录日志', 'Clean login logs', NULL, 3, NULL, 'login-log:clean', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/login-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'login-log:clean');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT m.`id`, '导出登录日志', 'Export login logs', NULL, 3, NULL, 'login-log:export', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` m
WHERE m.`route_path` = 'system/login-log'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'login-log:export');

-- -------------------------------------------------------------------
-- admin 角色授予操作日志、登录日志相关菜单
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND (m.`permission` LIKE 'oper-log:%' OR m.`permission` LIKE 'login-log:%');
