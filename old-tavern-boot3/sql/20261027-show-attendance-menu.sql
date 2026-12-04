-- 将现有出勤与时薪页面恢复为薪酬报表的独立菜单。MySQL 8。
-- 前置：已执行20261026-payroll-statements.sql；执行前备份system_menu，先在独立环境演练。
-- 仅调整名称、排序与可见性，保留原路径、状态、权限及角色关联，不自动授权。
START TRANSACTION;
UPDATE system_menu SET name='出勤与时薪',sort=4,visible=b'1'
WHERE parent_id=2386 AND component='mall/salary/attendance/index' AND deleted=b'0';
COMMIT;
-- 执行后核对菜单存在，刷新权限缓存并重新登录；相关角色须已有该菜单及salary:attendance:manage权限。
-- 回退仅按备份恢复该菜单名称、排序与可见性，保留全部出勤及工资记录。
