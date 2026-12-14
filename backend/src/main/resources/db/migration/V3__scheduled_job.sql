-- ===================================================================
-- V3 定时任务
-- 1) sys_job：任务定义（Cron、处理器、参数、启停、最近执行状态）
-- 2) sys_job_log：执行历史
-- 3) 系统管理下的定时任务菜单与按钮权限，并授予 admin 角色
-- 幂等：建表使用 IF NOT EXISTS，菜单种子先判重。
-- ===================================================================

CREATE TABLE IF NOT EXISTS `sys_job`
(
    `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `job_name`         VARCHAR(64)  NOT NULL COMMENT '任务名称',
    `handler_key`      VARCHAR(64)  NOT NULL COMMENT '执行器标识（后端白名单 Handler）',
    `cron_expression`  VARCHAR(128) NOT NULL COMMENT 'Cron 表达式（秒 分 时 日 月 周）',
    `job_params`       TEXT                  DEFAULT NULL COMMENT '任务参数（原样传给 Handler）',
    `status`           TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `remark`           VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    `last_run_time`    DATETIME              DEFAULT NULL COMMENT '最近执行时间',
    `last_run_status`  TINYINT               DEFAULT NULL COMMENT '最近执行结果：1-成功，0-失败，2-跳过',
    `last_run_message` VARCHAR(500)          DEFAULT NULL COMMENT '最近执行结果说明',
    `create_time`      DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time`      DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_job_name` (`job_name`),
    KEY `idx_job_status` (`status`),
    KEY `idx_job_handler` (`handler_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='定时任务';

CREATE TABLE IF NOT EXISTS `sys_job_log`
(
    `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `job_id`      BIGINT        NOT NULL COMMENT '任务 ID',
    `job_name`    VARCHAR(64)   NOT NULL COMMENT '任务名称（冗余，删除任务前的历史快照）',
    `handler_key` VARCHAR(64)   NOT NULL COMMENT '执行器标识',
    `status`      TINYINT       NOT NULL COMMENT '执行结果：1-成功，0-失败，2-跳过',
    `message`     VARCHAR(1000)          DEFAULT NULL COMMENT '结果说明',
    `start_time`  DATETIME               DEFAULT NULL COMMENT '开始时间',
    `end_time`    DATETIME               DEFAULT NULL COMMENT '结束时间',
    `duration_ms` BIGINT                 DEFAULT NULL COMMENT '耗时（毫秒）',
    PRIMARY KEY (`id`),
    KEY `idx_job_log_job` (`job_id`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='定时任务执行日志';

-- -------------------------------------------------------------------
-- 定时任务菜单与按钮权限
-- -------------------------------------------------------------------
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 2, '定时任务', 'Scheduled Jobs', 'menu.jobs', 2, 'system/job', 'job:list', 'timer', 60, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'job:list');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT j.`id`, '新增任务', 'Add job', NULL, 3, NULL, 'job:add', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` j
WHERE j.`route_path` = 'system/job'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'job:add');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT j.`id`, '编辑任务', 'Edit job', NULL, 3, NULL, 'job:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` j
WHERE j.`route_path` = 'system/job'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'job:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT j.`id`, '删除任务', 'Delete job', NULL, 3, NULL, 'job:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` j
WHERE j.`route_path` = 'system/job'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'job:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT j.`id`, '立即执行', 'Run now', NULL, 3, NULL, 'job:run', NULL, 4, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` j
WHERE j.`route_path` = 'system/job'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'job:run');

-- -------------------------------------------------------------------
-- admin 角色授予定时任务相关菜单
-- -------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND m.`permission` LIKE 'job:%';
