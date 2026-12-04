-- 薪酬目录保留工资、业绩、导出及独立出勤入口。MySQL 8；先执行既有薪酬菜单及工资单迁移。
-- 执行前备份system_menu和system_role_menu；仅在独立环境演练，不连接营业库。
-- 可重复执行；保留原ID、路径、状态、权限和角色关联，不自动增加授权。
-- 回退按备份主键恢复本脚本涉及的菜单名称/排序/可见性，不整库恢复或删除工资数据。
START TRANSACTION;
UPDATE system_menu SET name='薪酬报表' WHERE id=2386 AND path='/salary-report' AND deleted=b'0';
UPDATE system_menu SET name='出杯与工资',sort=1 WHERE parent_id=2386 AND component='mall/salary/bartender-cups/index' AND deleted=b'0';
UPDATE system_menu SET name='员工业绩',sort=2 WHERE parent_id=2386 AND component='mall/salary/server-commission/index' AND deleted=b'0';
UPDATE system_menu SET name='导出报表',sort=3 WHERE parent_id=2386 AND component='mall/salary/export/index' AND deleted=b'0';
UPDATE system_menu SET name='出勤与时薪',sort=4,visible=b'1' WHERE parent_id=2386 AND component='mall/salary/attendance/index' AND deleted=b'0';
-- 旧页面保留隐藏路由供兼容；活动在员工业绩页打开，发放在工资详情登记。
UPDATE system_menu SET visible=b'0' WHERE parent_id=2386 AND deleted=b'0'
  AND component IN ('mall/salary/activities/index','mall/salary/payments/index');
COMMIT;
-- 执行后刷新权限缓存并重新登录。只具备出勤/活动权限的账号保留旧URL访问能力，合并入口需按职责核对原查询权限；本脚本不提权。
