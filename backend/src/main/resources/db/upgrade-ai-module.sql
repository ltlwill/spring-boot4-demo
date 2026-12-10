-- ===================================================================
-- AI 助手模块升级脚本（仅执行于本题目的 adm_db，可重复执行）
-- 1) 新建 ai_provider / ai_model / ai_conversation / ai_message
-- 2) 新增「AI 助手」目录与「AI 对话」「模型配置」页面、按钮权限
-- 3) 授予内置 admin 角色（其他角色由管理员在角色授权中分配）
-- 说明：脚本不包含任何真实 API Key，Key 由「模型配置」页面加密保存
-- ===================================================================

CREATE TABLE IF NOT EXISTS `ai_provider`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `provider_code`  VARCHAR(64)  NOT NULL COMMENT '供应商编码，如 openai / deepseek',
    `provider_name`  VARCHAR(64)  NOT NULL COMMENT '供应商名称',
    `base_url`       VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容接口基础地址，如 https://api.openai.com/v1',
    `api_key_cipher` VARCHAR(1024)         DEFAULT NULL COMMENT 'API Key 密文（AES-256-GCM），为空表示未配置',
    `enabled`        TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `sort_order`     INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `remark`         VARCHAR(200) NOT NULL DEFAULT '' COMMENT '备注',
    `deleted`        BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`    DATETIME              DEFAULT NULL,
    `update_time`    DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_provider_code` (`provider_code`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 模型供应商';

CREATE TABLE IF NOT EXISTS `ai_model`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `provider_id`  BIGINT       NOT NULL COMMENT '所属供应商 ID',
    `model_code`   VARCHAR(128) NOT NULL COMMENT '模型编码，如 gpt-4o-mini',
    `display_name` VARCHAR(64)  NOT NULL COMMENT '展示名称',
    `enabled`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `sort_order`   INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `deleted`      BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`  DATETIME              DEFAULT NULL,
    `update_time`  DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_model_code` (`provider_id`, `model_code`, `deleted`),
    KEY `idx_ai_model_provider` (`provider_id`),
    CONSTRAINT `fk_ai_model_provider` FOREIGN KEY (`provider_id`) REFERENCES `ai_provider` (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 模型';

CREATE TABLE IF NOT EXISTS `ai_conversation`
(
    `id`                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `user_id`           BIGINT      NOT NULL COMMENT '会话所属用户 ID',
    `title`             VARCHAR(64) NOT NULL COMMENT '会话标题（取首条用户消息前20字）',
    `model_id`          BIGINT               DEFAULT NULL COMMENT '最近使用的模型 ID',
    `last_message_time` DATETIME             DEFAULT NULL COMMENT '最后消息时间',
    `deleted`           BIGINT      NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID',
    `create_time`       DATETIME             DEFAULT NULL,
    `update_time`       DATETIME             DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_ai_conversation_user` (`user_id`, `deleted`, `last_message_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 会话';

CREATE TABLE IF NOT EXISTS `ai_message`
(
    `id`                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `conversation_id`   BIGINT      NOT NULL COMMENT '所属会话 ID',
    `role`              VARCHAR(16) NOT NULL COMMENT '角色：user / assistant / system',
    `content`           MEDIUMTEXT  NOT NULL COMMENT '消息内容',
    `model_code`        VARCHAR(128)         DEFAULT NULL COMMENT '生成该消息的模型编码快照',
    `prompt_tokens`     INT                  DEFAULT NULL COMMENT '输入 token 数',
    `completion_tokens` INT                  DEFAULT NULL COMMENT '输出 token 数',
    `latency_ms`        INT                  DEFAULT NULL COMMENT '生成耗时（毫秒）',
    `status`            VARCHAR(16) NOT NULL DEFAULT 'success' COMMENT '状态：success / error / interrupted',
    `create_time`       DATETIME             DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_ai_message_conversation` (`conversation_id`, `id`),
    CONSTRAINT `fk_ai_message_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `ai_conversation` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 会话消息';

-- -------------------------------------------------------------------
-- 菜单与权限
-- -------------------------------------------------------------------
-- 目录：AI 助手
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT 0, 'AI 助手', 'AI Assistant', 'menu.ai', 1, NULL, NULL, 'bot', 50, 1, 1, 1, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `i18n_key` = 'menu.ai');

-- 页面：AI 对话
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, 'AI 对话', 'AI Chat', 'menu.aiChat', 2, 'ai/chat', 'ai:chat', 'message-square', 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`i18n_key` = 'menu.ai'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:chat');

-- 页面：模型配置
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '模型配置', 'Model Providers', 'menu.aiProvider', 2, 'ai/provider', 'ai:provider:list', 'settings-2', 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`i18n_key` = 'menu.ai'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:list');

-- 按钮权限：模型配置
INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '新增供应商', 'Add provider', NULL, 3, NULL, 'ai:provider:add', NULL, 1, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:add');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '编辑供应商', 'Edit provider', NULL, 3, NULL, 'ai:provider:update', NULL, 2, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:update');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '删除供应商', 'Delete provider', NULL, 3, NULL, 'ai:provider:delete', NULL, 3, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:delete');

INSERT INTO `sys_menu`
(`parent_id`, `menu_name`, `menu_name_en`, `i18n_key`, `menu_type`, `route_path`, `permission`, `icon`, `sort_order`, `visible`, `status`, `builtin`, `create_time`, `update_time`)
SELECT p.`id`, '测试连接', 'Test connection', NULL, 3, NULL, 'ai:provider:test', NULL, 4, 1, 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`route_path` = 'ai/provider'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `permission` = 'ai:provider:test');

-- 授予内置 admin 角色（对话页与模型配置页及其按钮）
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'admin'
  AND r.`deleted` = 0
  AND (m.`i18n_key` = 'menu.ai' OR m.`permission` LIKE 'ai:%');
