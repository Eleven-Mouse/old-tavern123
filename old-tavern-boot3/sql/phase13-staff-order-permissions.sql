-- 只登记下单权限，不自动扩大任何员工角色的操作权限。
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '员工堂食下单', 'order:dine-order:create', 3, 9, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent
WHERE parent.id = 2340 AND parent.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission = 'order:dine-order:create' AND existing.deleted = b'0');
