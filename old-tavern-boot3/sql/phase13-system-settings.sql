-- 系统设置：基础配置、通知配置、整库备份管理。
-- 备份文件位于部署服务器目录，由 yshop.backup.* 环境变量配置，切勿把数据库密码写入本脚本。
-- 兼容未支持 ADD COLUMN IF NOT EXISTS 的 MySQL 版本。
SET @schema_name := DATABASE();
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_operation_setting' AND column_name = 'currency_unit') = 0, 'ALTER TABLE yshop_store_operation_setting ADD COLUMN currency_unit varchar(10) NOT NULL DEFAULT ''CNY'' AFTER backup_reminder_enabled', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_operation_setting' AND column_name = 'popup_notification_enabled') = 0, 'ALTER TABLE yshop_store_operation_setting ADD COLUMN popup_notification_enabled bit(1) NOT NULL DEFAULT b''1'' AFTER currency_unit', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_operation_setting' AND column_name = 'sms_notification_enabled') = 0, 'ALTER TABLE yshop_store_operation_setting ADD COLUMN sms_notification_enabled bit(1) NOT NULL DEFAULT b''0'' AFTER popup_notification_enabled', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_operation_setting' AND column_name = 'wechat_notification_enabled') = 0, 'ALTER TABLE yshop_store_operation_setting ADD COLUMN wechat_notification_enabled bit(1) NOT NULL DEFAULT b''0'' AFTER sms_notification_enabled', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

START TRANSACTION;

UPDATE system_menu
SET name = '系统设置', parent_id = 0, path = '/settings', icon = 'ep:Setting', sort = 90,
    deleted = b'0', visible = b'1'
WHERE id = 2;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2420, '基础配置', '', 2, 1, 2, 'basic', 'ep:Shop', 'mall/store/system-setting/basic/index', 'SystemSettingBasic', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2421, '通知配置', '', 2, 2, 2, 'notification', 'ep:Bell', 'mall/store/system-setting/notification/index', 'SystemSettingNotification', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2422, '备份管理', '', 2, 3, 2, 'backup', 'ep:FolderOpened', 'mall/store/system-setting/backup/index', 'SystemSettingBackup', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2423, '查看备份', 'system:backup:query', 3, 1, 2422, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2424, '创建备份', 'system:backup:create', 3, 2, 2422, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2425, '恢复备份', 'system:backup:restore', 3, 3, 2422, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id),
  path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name),
  deleted = b'0', visible = b'1';

-- 将原桌台管理下的运营设置下线，避免同一配置出现两个入口。
UPDATE system_menu SET deleted = b'1', visible = b'0' WHERE id = 2381;
DELETE FROM system_role_menu WHERE menu_id = 2381;

-- 已具备系统设置菜单的角色取得基础/通知配置；备份权限只授予既有系统设置管理员。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT src.role_id, target.menu_id, src.creator, src.updater
FROM system_role_menu src
CROSS JOIN (SELECT 2420 AS menu_id UNION ALL SELECT 2421 UNION ALL SELECT 2422 UNION ALL SELECT 2423 UNION ALL SELECT 2424 UNION ALL SELECT 2425) target
WHERE src.menu_id = 2 AND src.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu exist_menu WHERE exist_menu.role_id = src.role_id AND exist_menu.menu_id = target.menu_id AND exist_menu.deleted = b'0');

-- 基础配置中的首页轮播图复用既有广告图接口，授予可访问基础配置的角色对应操作权限。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT src.role_id, target.menu_id, src.creator, src.updater
FROM system_role_menu src
CROSS JOIN (SELECT 2271 AS menu_id UNION ALL SELECT 2272 UNION ALL SELECT 2273 UNION ALL SELECT 2274) target
WHERE src.menu_id = 2420 AND src.deleted = b'0'
  AND EXISTS (SELECT 1 FROM system_menu menu WHERE menu.id = target.menu_id AND menu.deleted = b'0')
  AND NOT EXISTS (SELECT 1 FROM system_role_menu exist_menu WHERE exist_menu.role_id = src.role_id AND exist_menu.menu_id = target.menu_id AND exist_menu.deleted = b'0');

COMMIT;

SELECT id, name, type, parent_id, path, component FROM system_menu WHERE id IN (2, 2420, 2421, 2422, 2423, 2424, 2425) ORDER BY id;
