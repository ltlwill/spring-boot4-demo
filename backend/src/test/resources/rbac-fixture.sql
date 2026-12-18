DROP TABLE IF EXISTS sys_config;
DROP TABLE IF EXISTS sys_oper_log;
DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_dict_item;
DROP TABLE IF EXISTS sys_dict_type;
DROP TABLE IF EXISTS sys_role_menu;
DROP TABLE IF EXISTS sys_menu;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_dept;
CREATE TABLE sys_dept (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    parent_id BIGINT NOT NULL DEFAULT 0,
    dept_code VARCHAR(64) NOT NULL,
    dept_name VARCHAR(64) NOT NULL,
    dept_name_en VARCHAR(64),
    ancestors VARCHAR(500) NOT NULL DEFAULT '',
    sort_order INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    remark VARCHAR(255) NOT NULL DEFAULT '',
    version INT NOT NULL DEFAULT 0,
    deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME, update_time DATETIME,
    UNIQUE(dept_code, deleted)
);
CREATE TABLE sys_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    nickname VARCHAR(64), phone VARCHAR(32) UNIQUE, gender TINYINT NOT NULL DEFAULT 0,
    email VARCHAR(128), remark VARCHAR(200), password VARCHAR(128), wecom_user_id VARCHAR(64) UNIQUE,
    dept_id BIGINT,
    status TINYINT NOT NULL DEFAULT 1, version INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0, create_time DATETIME, update_time DATETIME
);
CREATE TABLE sys_role (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    role_name VARCHAR(64) NOT NULL, role_name_en VARCHAR(64), role_code VARCHAR(64) NOT NULL,
    status TINYINT NOT NULL DEFAULT 1, sort_order INT NOT NULL DEFAULT 0,
    remark VARCHAR(255), version INT NOT NULL DEFAULT 0,
    deleted BIGINT NOT NULL DEFAULT 0, create_time DATETIME, update_time DATETIME,
    UNIQUE(role_code, deleted)
);
CREATE TABLE sys_user_role (
    user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, PRIMARY KEY(user_id, role_id)
);
CREATE TABLE sys_menu (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    parent_id BIGINT NOT NULL DEFAULT 0,
    menu_name VARCHAR(64) NOT NULL,
    menu_name_en VARCHAR(64),
    i18n_key VARCHAR(64),
    menu_type TINYINT NOT NULL,
    route_path VARCHAR(255) UNIQUE,
    permission VARCHAR(64) UNIQUE,
    icon VARCHAR(32),
    sort_order INT NOT NULL DEFAULT 0,
    visible TINYINT NOT NULL DEFAULT 1,
    status TINYINT NOT NULL DEFAULT 1,
    builtin TINYINT NOT NULL DEFAULT 0,
    is_public TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME, update_time DATETIME
);
CREATE TABLE sys_role_menu (
    role_id BIGINT NOT NULL, menu_id BIGINT NOT NULL, PRIMARY KEY(role_id, menu_id)
);
CREATE TABLE sys_dict_type (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    dict_code VARCHAR(64) NOT NULL, dict_name VARCHAR(64) NOT NULL, dict_name_en VARCHAR(64),
    status TINYINT NOT NULL DEFAULT 1, sort_order INT NOT NULL DEFAULT 0,
    remark VARCHAR(255) NOT NULL DEFAULT '', deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME, update_time DATETIME,
    UNIQUE(dict_code, deleted)
);
CREATE TABLE sys_dict_item (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    dict_id BIGINT NOT NULL, item_value VARCHAR(64) NOT NULL, item_label VARCHAR(64) NOT NULL,
    item_label_en VARCHAR(64), tag_type VARCHAR(16),
    status TINYINT NOT NULL DEFAULT 1, sort_order INT NOT NULL DEFAULT 0,
    deleted BIGINT NOT NULL DEFAULT 0, create_time DATETIME, update_time DATETIME,
    UNIQUE(dict_id, item_value, deleted)
);
INSERT INTO sys_user (id, username, nickname, password) VALUES
(1, 'admin', '管理员', '$2a$10$Ng2pngewmvGwaQSb8vQHk.D.uYj8ROXm4pBaeKAJkckI7hrycXhvS'),
(2, 'reader', '只读用户', 'reader-pass'),
(3, 'unassigned', '未分配', NULL),
(4, 'operator', '授权操作员', NULL);
INSERT INTO sys_role (id, role_name, role_name_en, role_code, status, sort_order) VALUES (1, '超级管理员', 'Administrator', 'admin', 1, 0), (2, '只读角色', 'Reader', 'reader', 1, 10), (3, '授权操作员', 'Grant Operator', 'operator', 1, 20), (4, '停用角色', 'Disabled Role', 'disabled_role', 0, 30);
INSERT INTO sys_user_role (user_id, role_id) VALUES (1, 1), (2, 2), (4, 3);
INSERT INTO sys_menu (id, parent_id, menu_name, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (1, 0, '首页', 'menu.dashboard', 2, 'dashboard', NULL, 'home', 0, 1, 1, 1),
       (2, 0, '系统管理', 'menu.system', 1, NULL, NULL, 'settings', 10, 1, 1, 1),
       (3, 2, '用户管理', 'menu.users', 2, 'system/user', 'user:list', 'users', 10, 1, 1, 1),
       (4, 3, '新增用户', NULL, 3, NULL, 'user:add', NULL, 1, 1, 1, 1),
       (5, 3, '编辑用户', NULL, 3, NULL, 'user:update', NULL, 2, 1, 1, 1),
       (6, 3, '删除用户', NULL, 3, NULL, 'user:delete', NULL, 3, 1, 1, 1),
       (7, 3, '分配角色', NULL, 3, NULL, 'user:assign-role', NULL, 4, 1, 1, 1),
       (8, 2, '角色管理', 'menu.roles', 2, 'system/role', 'role:list', 'shield-check', 20, 1, 1, 1),
       (9, 8, '新增角色', NULL, 3, NULL, 'role:add', NULL, 1, 1, 1, 1),
       (10, 8, '编辑角色', NULL, 3, NULL, 'role:update', NULL, 2, 1, 1, 1),
       (11, 8, '删除角色', NULL, 3, NULL, 'role:delete', NULL, 3, 1, 1, 1),
       (12, 8, '权限授权', NULL, 3, NULL, 'role:grant', NULL, 4, 1, 1, 1),
       (13, 2, '菜单管理', 'menu.menus', 2, 'system/menu', 'menu:list', 'menu', 30, 1, 1, 1),
       (14, 13, '新增菜单', NULL, 3, NULL, 'menu:add', NULL, 1, 1, 1, 1),
       (15, 13, '编辑菜单', NULL, 3, NULL, 'menu:update', NULL, 2, 1, 1, 1),
       (16, 13, '删除菜单', NULL, 3, NULL, 'menu:delete', NULL, 3, 1, 1, 1),
       (17, 3, '重置密码', NULL, 3, NULL, 'user:reset-password', NULL, 5, 1, 1, 1),
       (18, 2, '数据字典', 'menu.dict', 2, 'system/dict', 'dict:list', 'book-open', 40, 1, 1, 1),
       (19, 18, '新增字典', NULL, 3, NULL, 'dict:add', NULL, 1, 1, 1, 1),
       (20, 18, '编辑字典', NULL, 3, NULL, 'dict:update', NULL, 2, 1, 1, 1),
       (21, 18, '删除字典', NULL, 3, NULL, 'dict:delete', NULL, 3, 1, 1, 1);
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10), (1, 11), (1, 12), (1, 13), (1, 14), (1, 15), (1, 16), (1, 17),
(1, 18), (1, 19), (1, 20), (1, 21),
(2, 2), (2, 3),
(3, 2), (3, 3), (3, 7), (3, 8), (3, 9), (3, 10), (3, 12),
(4, 2), (4, 3), (4, 6);
INSERT INTO sys_dict_type (id, dict_code, dict_name, dict_name_en, status, sort_order, remark) VALUES
(1, 'common_status', '通用状态', 'Common status', 1, 0, '启用 / 禁用状态');
INSERT INTO sys_dict_item (id, dict_id, item_value, item_label, item_label_en, tag_type, status, sort_order) VALUES
(1, 1, '1', '启用', 'Enabled', 'success', 1, 1),
(2, 1, '0', '禁用', 'Disabled', 'default', 1, 2);
CREATE TABLE sys_oper_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT, username VARCHAR(64), module VARCHAR(64), action VARCHAR(64),
    oper_type TINYINT, method VARCHAR(255), request_method VARCHAR(10), request_url VARCHAR(500),
    request_params TEXT, status TINYINT, response_message VARCHAR(500), error_message VARCHAR(1000),
    client_ip VARCHAR(64), user_agent VARCHAR(500), duration_ms BIGINT, oper_time DATETIME
);
CREATE TABLE sys_login_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT, username VARCHAR(64), event_type TINYINT, auth_type TINYINT,
    status TINYINT, message VARCHAR(500), client_ip VARCHAR(64), user_agent VARCHAR(500),
    login_time DATETIME
);
CREATE TABLE sys_config (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    config_key VARCHAR(128) NOT NULL UNIQUE,
    config_value VARCHAR(500) NOT NULL,
    value_type VARCHAR(16) NOT NULL DEFAULT 'string',
    config_group VARCHAR(64) NOT NULL,
    config_name VARCHAR(64) NOT NULL,
    config_name_en VARCHAR(64),
    description VARCHAR(255),
    description_en VARCHAR(255),
    sort_order INT NOT NULL DEFAULT 0,
    update_by BIGINT,
    create_time DATETIME,
    update_time DATETIME
);
