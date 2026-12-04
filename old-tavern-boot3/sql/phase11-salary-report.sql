-- 薪酬按钮使用 2440-2442，避开验券权限的 2390-2395。
-- 薪酬报表菜单及权限。执行后，拥有经营分析权限的角色自动获得查询与导出权限。
START TRANSACTION;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2386, '薪酬报表', '', 1, 51, 0, '/salary-report', 'ep:Money', '', 'SalaryReportRoot', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2387, '出杯与工资', 'salary:report:query', 2, 1, 2386, 'bartender-cups', 'ep:CoffeeCup', 'mall/salary/bartender-cups/index', 'SalaryBartenderCups', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2388, '员工业绩', 'salary:report:query', 2, 2, 2386, 'server-commission', 'ep:User', 'mall/salary/server-commission/index', 'SalaryServerCommission', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2389, '导出报表', 'salary:report:export', 2, 3, 2386, 'export', 'ep:Download', 'mall/salary/export/index', 'SalaryExport', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2440, '薪酬报表查询', 'salary:report:query', 3, 1, 2387, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2441, '服务员提成查询', 'salary:report:query', 3, 1, 2388, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2442, '薪酬报表导出', 'salary:report:export', 3, 1, 2389, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT role_menu.role_id, salary_menu.menu_id, role_menu.creator, role_menu.updater
FROM system_role_menu role_menu
CROSS JOIN (SELECT 2386 AS menu_id UNION ALL SELECT 2387 UNION ALL SELECT 2388 UNION ALL SELECT 2389 UNION ALL SELECT 2440 UNION ALL SELECT 2441 UNION ALL SELECT 2442) salary_menu
WHERE role_menu.menu_id = 2371 AND role_menu.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing_menu WHERE existing_menu.role_id = role_menu.role_id AND existing_menu.menu_id = salary_menu.menu_id AND existing_menu.deleted = b'0');
COMMIT;
