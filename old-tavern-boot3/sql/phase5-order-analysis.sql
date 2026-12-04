-- 经营分析菜单及权限。执行后，拥有订单管理菜单的角色自动获得查看与导出权限。
START TRANSACTION;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2370, '经营分析', '', 1, 50, 0, '/analysis', 'ep:DataAnalysis', '', 'OrderAnalysisRoot', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2371, '经营数据', 'order:analysis:query', 2, 1, 2370, 'order-analysis', 'ep:TrendCharts', 'mall/order/analysis/index', 'OrderAnalysis', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2380, '经营数据导出', 'order:analysis:export', 3, 1, 2371, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
-- 注意：导出按钮原用 2372，与 phase4 的“促销权益”菜单（type=2）冲突；
-- ON DUPLICATE KEY UPDATE 必须带上 type，否则 ID 冲突时残留旧 type，菜单会被错误显示为按钮。
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT role_menu.role_id, analysis_menu.menu_id, role_menu.creator, role_menu.updater
FROM system_role_menu role_menu
CROSS JOIN (SELECT 2370 AS menu_id UNION ALL SELECT 2371 UNION ALL SELECT 2380) analysis_menu
WHERE role_menu.menu_id = 2175 AND role_menu.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing_menu WHERE existing_menu.role_id = role_menu.role_id AND existing_menu.menu_id = analysis_menu.menu_id AND existing_menu.deleted = b'0');
COMMIT;
