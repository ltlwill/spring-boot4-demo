-- ===================================================================
-- V1 基线结构（MySQL 8.x，仅本项目 adm_db）
-- 新环境空库启动时由 Flyway 自动执行；已存在的库通过 baseline 跳过本脚本。
-- 该文件一经发布不得修改，后续结构变更请新增 Vn__xxx.sql。
-- ===================================================================

-- -------------------------------------------------------------------
-- 用户 / 角色
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    `username`      VARCHAR(64)  NOT NULL COMMENT '用户名',
    `nickname`      VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    `phone`         VARCHAR(32)           DEFAULT NULL COMMENT '手机号',
    `gender`        TINYINT      NOT NULL DEFAULT 0 COMMENT '性别：0-未知，1-男，2-女',
    `email`         VARCHAR(128)          DEFAULT NULL COMMENT '邮箱',
    `remark`        VARCHAR(200)          DEFAULT NULL COMMENT '备注',
    `password`      VARCHAR(128)          DEFAULT NULL COMMENT '密码（加密存储）',
    `wecom_user_id` VARCHAR(64)           DEFAULT NULL COMMENT '企业微信成员 UserId（扫码登录绑定）',
    `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
    `create_time`   DATETIME              DEFAULT NULL COMMENT '创建时间',
    `update_time`   DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_phone` (`phone`),
    UNIQUE KEY `uk_wecom_user_id` (`wecom_user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统用户表';

CREATE TABLE IF NOT EXISTS `sys_role`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `role_name`    VARCHAR(64)  NOT NULL,
    `role_name_en` VARCHAR(64)           DEFAULT NULL COMMENT '角色英文名称，为空时回退中文名称',
    `role_code`    VARCHAR(64)  NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `sort_order`  INT          NOT NULL DEFAULT 0,
    `remark`      VARCHAR(255) NOT NULL DEFAULT '',
    `version`     INT          NOT NULL DEFAULT 0,
    `deleted`     BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time` DATETIME              DEFAULT NULL,
    `update_time` DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_code_deleted` (`role_code`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统角色';

CREATE TABLE IF NOT EXISTS `sys_user_role`
(
    `user_id` BIGINT NOT NULL,
    `role_id` BIGINT NOT NULL,
    PRIMARY KEY (`user_id`, `role_id`),
    KEY `idx_user_role_role` (`role_id`),
    CONSTRAINT `fk_user_role_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_user_role_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户角色关联';

-- -------------------------------------------------------------------
-- 菜单 / 授权
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_menu`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT,
    `parent_id`    BIGINT       NOT NULL DEFAULT 0,
    `menu_name`    VARCHAR(64)  NOT NULL,
    `menu_name_en` VARCHAR(64)           DEFAULT NULL COMMENT '菜单英文名称，为空时回退中文名称',
    `i18n_key`     VARCHAR(64)           DEFAULT NULL,
    `menu_type`    TINYINT      NOT NULL COMMENT '1-目录，2-菜单，3-按钮，4-外链',
    `route_path`   VARCHAR(255)          DEFAULT NULL COMMENT '路由路径或外链地址',
    `permission`   VARCHAR(64)           DEFAULT NULL,
    `icon`         VARCHAR(32)           DEFAULT NULL,
    `sort_order`   INT          NOT NULL DEFAULT 0,
    `visible`      TINYINT      NOT NULL DEFAULT 1,
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `builtin`      TINYINT      NOT NULL DEFAULT 0,
    `create_time`  DATETIME              DEFAULT NULL,
    `update_time`  DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_menu_permission` (`permission`),
    UNIQUE KEY `uk_menu_route` (`route_path`),
    KEY `idx_menu_parent` (`parent_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统菜单';

CREATE TABLE IF NOT EXISTS `sys_role_menu`
(
    `role_id` BIGINT NOT NULL,
    `menu_id` BIGINT NOT NULL,
    PRIMARY KEY (`role_id`, `menu_id`),
    KEY `idx_role_menu_menu` (`menu_id`),
    CONSTRAINT `fk_role_menu_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_role_menu_menu` FOREIGN KEY (`menu_id`) REFERENCES `sys_menu` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='角色菜单关联';

-- -------------------------------------------------------------------
-- 数据字典
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_dict_type`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT,
    `dict_code`    VARCHAR(64)  NOT NULL COMMENT '字典编码，全局唯一',
    `dict_name`    VARCHAR(64)  NOT NULL,
    `dict_name_en` VARCHAR(64)           DEFAULT NULL COMMENT '字典英文名称，为空时回退中文名称',
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `sort_order`   INT          NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255) NOT NULL DEFAULT '',
    `deleted`      BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`  DATETIME              DEFAULT NULL,
    `update_time`  DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_type_code` (`dict_code`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典类型';

CREATE TABLE IF NOT EXISTS `sys_dict_item`
(
    `id`            BIGINT      NOT NULL AUTO_INCREMENT,
    `dict_id`       BIGINT      NOT NULL,
    `item_value`    VARCHAR(64) NOT NULL,
    `item_label`    VARCHAR(64) NOT NULL,
    `item_label_en` VARCHAR(64)          DEFAULT NULL,
    `tag_type`      VARCHAR(16)          DEFAULT NULL COMMENT '标签样式：default/success/warning/error/info',
    `status`        TINYINT     NOT NULL DEFAULT 1,
    `sort_order`    INT         NOT NULL DEFAULT 0,
    `deleted`       BIGINT      NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用字典值',
    `create_time`   DATETIME             DEFAULT NULL,
    `update_time`   DATETIME             DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_item_value` (`dict_id`, `item_value`, `deleted`),
    KEY `idx_dict_item_dict` (`dict_id`),
    CONSTRAINT `fk_dict_item_type` FOREIGN KEY (`dict_id`) REFERENCES `sys_dict_type` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='字典项';

-- -------------------------------------------------------------------
-- 文件管理
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_file`
(
    `id`            BIGINT       NOT NULL AUTO_INCREMENT,
    `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名（用户可见，可重命名）',
    `storage_key`   VARCHAR(255) NOT NULL COMMENT '存储键：yyyy/MM/uuid.ext，相对 file.base-path',
    `content_type`  VARCHAR(128)          DEFAULT NULL COMMENT 'MIME 类型',
    `ext`           VARCHAR(16)           DEFAULT NULL COMMENT '扩展名（小写，不含点）',
    `size`          BIGINT       NOT NULL DEFAULT 0 COMMENT '文件字节数',
    `biz_type`      VARCHAR(64)           DEFAULT NULL COMMENT '业务类型（通用附件关联）',
    `biz_id`        VARCHAR(64)           DEFAULT NULL COMMENT '业务 ID（通用附件关联）',
    `uploader_id`   BIGINT                DEFAULT NULL COMMENT '上传人用户 ID',
    `remark`        VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    `deleted`       BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID',
    `create_time`   DATETIME              DEFAULT NULL,
    `update_time`   DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_file_biz` (`biz_type`, `biz_id`),
    KEY `idx_file_uploader` (`uploader_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='文件元数据';

-- -------------------------------------------------------------------
-- AI 助手
-- -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `ai_provider`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT,
    `provider_code`  VARCHAR(64)  NOT NULL COMMENT '供应商编码，如 openai / deepseek',
    `provider_name`  VARCHAR(64)  NOT NULL COMMENT '供应商名称',
    `logo_url`       VARCHAR(255)          DEFAULT NULL COMMENT '供应商 Logo 地址',
    `base_url`       VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容接口基础地址',
    `api_key_cipher` VARCHAR(1024)         DEFAULT NULL COMMENT 'API Key 密文（AES-256-GCM），为空表示未配置',
    `enabled`        TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `sort_order`     INT          NOT NULL DEFAULT 0,
    `remark`         VARCHAR(200) NOT NULL DEFAULT '',
    `deleted`        BIGINT       NOT NULL DEFAULT 0 COMMENT '未删除为0，删除后为自身ID以允许复用编码',
    `create_time`    DATETIME              DEFAULT NULL,
    `update_time`    DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_provider_code` (`provider_code`, `deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 模型供应商';

CREATE TABLE IF NOT EXISTS `ai_model`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT,
    `provider_id`  BIGINT       NOT NULL COMMENT '所属供应商 ID',
    `model_code`   VARCHAR(128) NOT NULL COMMENT '模型编码，如 gpt-4o-mini',
    `display_name` VARCHAR(64)  NOT NULL COMMENT '展示名称',
    `enabled`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-停用',
    `sort_order`   INT          NOT NULL DEFAULT 0,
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
    `id`                BIGINT      NOT NULL AUTO_INCREMENT,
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
    `id`                BIGINT      NOT NULL AUTO_INCREMENT,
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
