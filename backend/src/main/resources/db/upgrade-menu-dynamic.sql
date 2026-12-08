-- ===================================================================
-- 动态菜单 + 外链菜单升级脚本（仅执行于本题目的 adm_db，勿用于 ai_db）
-- 1) 扩宽 route_path 以容纳外链 URL
-- 2) 更新 menu_type 注释：新增 4-外链
-- 无新增列、无数据迁移；现有菜单与授权不受影响
-- ===================================================================

ALTER TABLE `sys_menu`
    MODIFY COLUMN `menu_type` TINYINT NOT NULL COMMENT '1-目录，2-菜单，3-按钮，4-外链',
    MODIFY COLUMN `route_path` VARCHAR(255) DEFAULT NULL COMMENT '路由路径或外链地址（页面填路径，外链填 http(s) URL）';
