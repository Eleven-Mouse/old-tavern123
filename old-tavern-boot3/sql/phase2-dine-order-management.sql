-- 堂食订单管理补齐：新增导出权限，并将权限授予已有堂食订单查询角色。
-- 在 phase2-dine-order.sql 已执行后运行；不修改旧商城订单菜单和接口。
START TRANSACTION;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2344, '堂食订单导出', 'order:dine-order:export', 3, 4, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '', '', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), deleted = b'0', visible = b'1';

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2345, '操作日志', '', 2, 2, 2175, 'dine-operation-log', 'ep:Document', 'mall/order/dine-order/log', 'DineOrderOperationLog', 0, b'1', b'1', b'1', '', '', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';

INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT source.role_id, 2344, source.creator, source.updater
FROM system_role_menu source
WHERE source.menu_id = 2341 AND source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu target
    WHERE target.role_id = source.role_id AND target.menu_id = 2344
      AND target.deleted = b'0'
  );

INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT source.role_id, 2345, source.creator, source.updater
FROM system_role_menu source
WHERE source.menu_id = 2341 AND source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu target
    WHERE target.role_id = source.role_id AND target.menu_id = 2345
      AND target.deleted = b'0'
  );

COMMIT;
