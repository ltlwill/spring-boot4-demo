DROP TABLE IF EXISTS sys_file;

CREATE TABLE sys_file (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    original_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(128),
    ext VARCHAR(16),
    size BIGINT NOT NULL DEFAULT 0,
    biz_type VARCHAR(64),
    biz_id VARCHAR(64),
    uploader_id BIGINT,
    remark VARCHAR(255),
    deleted BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME,
    update_time DATETIME
);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_name_en, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (22, 2, '文件管理', 'Files', 'menu.file', 2, 'system/file', 'file:list', 'folder', 50, 1, 1, 1),
       (23, 22, '上传文件', NULL, NULL, 3, NULL, 'file:upload', NULL, 1, 1, 1, 1),
       (24, 22, '编辑文件', NULL, NULL, 3, NULL, 'file:update', NULL, 2, 1, 1, 1),
       (25, 22, '删除文件', NULL, NULL, 3, NULL, 'file:delete', NULL, 3, 1, 1, 1),
       (26, 22, '下载文件', NULL, NULL, 3, NULL, 'file:download', NULL, 4, 1, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES (1, 22), (1, 23), (1, 24), (1, 25), (1, 26);
