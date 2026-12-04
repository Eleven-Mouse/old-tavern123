-- 服务员桌台操作及直接改单授权。仅在独立测试环境演练后，由受控发布流程执行。
-- 依赖：单店 RBAC 初始化已完成，堂食父菜单为 2340。
-- 执行前备份 system_menu、system_role_menu，记录预检结果及本次新增记录 ID。
-- 幂等：只补缺失菜单与授权；不授予制作、出品、收款或赠饮批准权限。
-- 回退：按备份及新增 ID 撤销本轮授权，不删除原角色已有权限。
SELECT r.id,r.code,m.permission,rm.id AS existing_grant_id
FROM system_role r CROSS JOIN system_menu m
LEFT JOIN system_role_menu rm ON rm.role_id=r.id AND rm.menu_id=m.id AND rm.deleted=b'0'
WHERE r.deleted=b'0' AND r.code IN ('tavern_owner','tavern_head_bartender','tavern_waiter')
  AND m.deleted=b'0' AND m.permission IN ('order:dine-order:table-op','order:dine-order:edit','order:dine-order:refund');

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_staff_direct_adjustment$$
CREATE PROCEDURE migrate_staff_direct_adjustment()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  IF EXISTS(SELECT code FROM system_role WHERE deleted=b'0'
      AND code IN ('tavern_owner','tavern_head_bartender','tavern_waiter') GROUP BY code HAVING COUNT(*) > 1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='staff adjustment precheck: duplicated role code';
  END IF;
  IF EXISTS(SELECT 1 FROM system_menu WHERE permission='order:dine-order:table-op' AND deleted=b'0' AND status<>0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='staff adjustment precheck: table operation permission is disabled';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0')
     OR (SELECT COUNT(*) FROM system_role WHERE code='tavern_waiter' AND deleted=b'0' AND status=0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='staff adjustment precheck: dine menu or active waiter role missing/duplicated';
  END IF;
  IF (SELECT COUNT(DISTINCT permission) FROM system_menu WHERE deleted=b'0' AND status=0
      AND permission IN ('order:dine-order:edit','order:dine-order:refund')) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='staff adjustment precheck: edit/refund permission missing';
  END IF;
  START TRANSACTION;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '桌台操作','order:dine-order:table-op',3,95,2340,'','','',0,b'1',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:dine-order:table-op' AND deleted=b'0');
  INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
    SELECT DISTINCT r.id,m.id,'1','1',b'0' FROM system_role r
    JOIN system_menu m ON m.deleted=b'0' AND m.status=0
      AND (m.permission='order:dine-order:table-op'
        OR (r.code='tavern_waiter' AND m.permission IN ('order:dine-order:edit','order:dine-order:refund')))
    WHERE r.deleted=b'0' AND r.status=0 AND r.code IN ('tavern_owner','tavern_head_bartender','tavern_waiter')
      AND NOT EXISTS(SELECT 1 FROM system_role_menu old WHERE old.role_id=r.id AND old.menu_id=m.id AND old.deleted=b'0');
  COMMIT;
END$$
CALL migrate_staff_direct_adjustment()$$
DROP PROCEDURE migrate_staff_direct_adjustment$$
DELIMITER ;

-- 新流程不改写历史待确认批次；发布前逐笔核对，不直接批量 UPDATE。
SELECT b.id AS batch_id,b.order_id,b.state,o.table_code,o.order_state
FROM yshop_dine_order_batch b JOIN yshop_store_order o ON o.id=b.order_id
WHERE b.state=10 AND o.paid=0 AND o.order_state BETWEEN 10 AND 60 AND o.deleted=b'0';
-- 执行后按受控流程清理权限缓存并重新登录，以真实服务员账号验收。
