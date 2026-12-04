-- 移除独立出杯统计菜单；不删除出品事件、工资、订单或原查询权限。
-- 先备份system_menu及system_role_menu；菜单变更需在独立环境核对，执行后刷新权限缓存并重新登录。
-- 可重复执行；回退仅从备份恢复匹配菜单的类型/父级/组件/可见性，不整库恢复，不重置角色授权。
DELIMITER $$
DROP PROCEDURE IF EXISTS remove_production_cups_menu$$
CREATE PROCEDURE remove_production_cups_menu()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  IF EXISTS(SELECT 1 FROM system_menu WHERE permission='order:production-cups:query'
      AND component='mall/salary/production-cups/index' AND type=2 AND deleted=b'0')
    AND NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production menu precheck failed: dine order menu missing';
  END IF;
  START TRANSACTION;
  -- 转为不可见的权限按钮，保留已有ID、状态和角色关联，不借迁移提升工资权限。
  UPDATE system_menu SET name='出品记录查询',type=3,parent_id=2340,path='',icon='',component='',component_name=NULL,visible=b'0'
    WHERE permission='order:production-cups:query' AND component='mall/salary/production-cups/index' AND type=2 AND deleted=b'0';
  -- 仅隐藏本批原先创建的空目录；如挂有其他有效页面则保留。
  UPDATE system_menu root LEFT JOIN system_menu child ON child.parent_id=root.id
    AND child.type IN (1,2) AND child.status=0 AND child.visible=b'1' AND child.deleted=b'0'
    SET root.visible=b'0'
    WHERE root.path='/production' AND root.component_name='ProductionRoot' AND root.deleted=b'0' AND child.id IS NULL;
  COMMIT;
END$$
CALL remove_production_cups_menu()$$
DROP PROCEDURE remove_production_cups_menu$$
DELIMITER ;
