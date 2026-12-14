DROP TABLE IF EXISTS sys_job_log;
DROP TABLE IF EXISTS sys_job;
CREATE TABLE sys_job (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    job_name VARCHAR(64) NOT NULL UNIQUE,
    handler_key VARCHAR(64) NOT NULL,
    cron_expression VARCHAR(128) NOT NULL,
    job_params TEXT,
    status TINYINT NOT NULL DEFAULT 1,
    remark VARCHAR(255) NOT NULL DEFAULT '',
    last_run_time DATETIME,
    last_run_status TINYINT,
    last_run_message VARCHAR(500),
    create_time DATETIME,
    update_time DATETIME
);
CREATE TABLE sys_job_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    job_id BIGINT NOT NULL,
    job_name VARCHAR(64) NOT NULL,
    handler_key VARCHAR(64) NOT NULL,
    status TINYINT NOT NULL,
    message VARCHAR(1000),
    start_time DATETIME,
    end_time DATETIME,
    duration_ms BIGINT
);
INSERT INTO sys_menu (parent_id, menu_name, i18n_key, menu_type, route_path, permission, icon, sort_order, visible, status, builtin)
VALUES (2, '定时任务', 'menu.jobs', 2, 'system/job', 'job:list', 'timer', 60, 1, 1, 1);
INSERT INTO sys_menu (parent_id, menu_name, menu_type, permission, sort_order, visible, status, builtin)
SELECT id, '新增任务', 3, 'job:add', 1, 1, 1, 1 FROM sys_menu WHERE route_path = 'system/job';
INSERT INTO sys_menu (parent_id, menu_name, menu_type, permission, sort_order, visible, status, builtin)
SELECT id, '编辑任务', 3, 'job:update', 2, 1, 1, 1 FROM sys_menu WHERE route_path = 'system/job';
INSERT INTO sys_menu (parent_id, menu_name, menu_type, permission, sort_order, visible, status, builtin)
SELECT id, '删除任务', 3, 'job:delete', 3, 1, 1, 1 FROM sys_menu WHERE route_path = 'system/job';
INSERT INTO sys_menu (parent_id, menu_name, menu_type, permission, sort_order, visible, status, builtin)
SELECT id, '立即执行', 3, 'job:run', 4, 1, 1, 1 FROM sys_menu WHERE route_path = 'system/job';
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r CROSS JOIN sys_menu m
WHERE r.role_code = 'admin' AND m.permission LIKE 'job:%';
