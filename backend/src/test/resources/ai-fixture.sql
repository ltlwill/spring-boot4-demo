DROP TABLE IF EXISTS ai_message;
DROP TABLE IF EXISTS ai_conversation;
DROP TABLE IF EXISTS ai_model;
DROP TABLE IF EXISTS ai_provider;

CREATE TABLE ai_provider (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    provider_code VARCHAR(64) NOT NULL,
    provider_name VARCHAR(64) NOT NULL,
    logo_url VARCHAR(255),
    base_url VARCHAR(255) NOT NULL,
    api_key_cipher VARCHAR(1024),
    enabled TINYINT NOT NULL DEFAULT 1,
    sort_order INT NOT NULL DEFAULT 0,
    remark VARCHAR(200) NOT NULL DEFAULT '',
    deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME,
    update_time DATETIME,
    UNIQUE(provider_code, deleted)
);

CREATE TABLE ai_model (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    provider_id BIGINT NOT NULL,
    model_code VARCHAR(128) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    sort_order INT NOT NULL DEFAULT 0,
    deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME,
    update_time DATETIME,
    UNIQUE(provider_id, model_code, deleted)
);

CREATE TABLE ai_conversation (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(64) NOT NULL,
    model_id BIGINT,
    last_message_time DATETIME,
    deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME,
    update_time DATETIME
);

CREATE TABLE ai_message (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(16) NOT NULL,
    content CLOB NOT NULL,
    model_code VARCHAR(128),
    prompt_tokens INT,
    completion_tokens INT,
    latency_ms INT,
    status VARCHAR(16) NOT NULL DEFAULT 'success',
    create_time DATETIME
);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_name_en, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (100, 0, 'AI 助手', 'AI Assistant', 'menu.ai', 1, NULL, NULL, 'bot', 50, 1, 1, 1),
       (101, 100, 'AI 对话', 'AI Chat', 'menu.aiChat', 2, 'ai/chat', 'ai:chat', 'message-square', 1, 1, 1, 1),
       (102, 100, '模型配置', 'Model Providers', 'menu.aiProvider', 2, 'ai/provider', 'ai:provider:list', 'settings-2', 2, 1, 1, 1),
       (103, 102, '新增供应商', 'Add provider', NULL, 3, NULL, 'ai:provider:add', NULL, 1, 1, 1, 1),
       (104, 102, '编辑供应商', 'Edit provider', NULL, 3, NULL, 'ai:provider:update', NULL, 2, 1, 1, 1),
       (105, 102, '删除供应商', 'Delete provider', NULL, 3, NULL, 'ai:provider:delete', NULL, 3, 1, 1, 1),
       (106, 102, '测试连接', 'Test connection', NULL, 3, NULL, 'ai:provider:test', NULL, 4, 1, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 100), (1, 101), (1, 102), (1, 103), (1, 104), (1, 105), (1, 106);
