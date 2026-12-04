-- 服务员端换桌与清台权限（M3）。
-- 依赖：20261025-single-store-rbac.sql 已执行（存在 parent 2340 与 tavern_* 角色）。
-- 幂等：可重复执行，不新增已有菜单/授权，不删除任何数据。
-- 前置：备份 system_menu/system_role_menu；执行后重启应用清除权限缓存。
-- 回退：按 system_role_menu 备份主键删除本次插入行，再停用或删除本菜单按钮（按 id）。
DELIMITER $$

DROP PROCEDURE IF EXISTS migrate_staff_table_operation$$
CREATE PROCEDURE migrate_staff_table_operation()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;

  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'staff table-op precheck: dine menu 2340 missing';
  END IF;
  IF EXISTS(SELECT code FROM system_role WHERE deleted=b'0' AND code IN
      ('tavern_owner','tavern_head_bartender','tavern_waiter')
      GROUP BY code HAVING COUNT(*) > 1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'staff table-op precheck: duplicate role code';
  END IF;

  START TRANSACTION;

  -- 1) 员工端换桌/清台按钮权限（挂在堂食菜单 2340 下，不进入后台桌台管理树）
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '换桌与清台','order:dine-order:table-op',3,95,2340,'','','',0,b'1',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:dine-order:table-op' AND deleted=b'0');

  -- 2) 授权：店长、主调、服务员（不论角色是既有还是本轮新建，均补齐）
  INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
    SELECT DISTINCT r.id,m.id,'1','1',b'0'
    FROM system_role r
    JOIN system_menu m ON m.permission='order:dine-order:table-op' AND m.deleted=b'0' AND m.status=0
    WHERE r.deleted=b'0' AND r.status=0
      AND r.code IN ('tavern_owner','tavern_head_bartender','tavern_waiter')
      AND NOT EXISTS(SELECT 1 FROM system_role_menu old
        WHERE old.role_id=r.id AND old.menu_id=m.id AND old.deleted=b'0');

  COMMIT;
END$$
CALL migrate_staff_table_operation()$$
DROP PROCEDURE migrate_staff_table_operation$$
DELIMITER ;

-- 验收：三角色可查到 order:dine-order:table-op；兼职/财务查不到。
SELECT r.code,r.name,m.permission FROM system_role r
JOIN system_role_menu rm ON rm.role_id=r.id AND rm.deleted=b'0'
JOIN system_menu m ON m.id=rm.menu_id AND m.deleted=b'0'
WHERE r.deleted=b'0' AND r.code IN ('tavern_owner','tavern_head_bartender','tavern_waiter','tavern_part_time','tavern_finance')
  AND m.permission='order:dine-order:table-op';
