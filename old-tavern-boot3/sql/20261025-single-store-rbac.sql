-- 单店六角色及细分权限。MySQL 8；先备份 system_role/system_menu/system_role_menu/system_user_role。
-- 不分配员工角色、不覆盖已有角色授权、不删除部门/店铺/订单历史。
-- 新安装：导入全量 SQL 后执行；升级：单店迁移与既有 phase 脚本完成后执行。
-- 同一版本重复执行不增加已有角色权限。执行后重启应用清除本地/Redis 权限缓存。
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_single_store_rbac$$
CREATE PROCEDURE migrate_single_store_rbac()
BEGIN
  DECLARE depth INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    DROP TEMPORARY TABLE IF EXISTS rbac_new_roles;
    DROP TEMPORARY TABLE IF EXISTS rbac_seed_roles;
    DROP TEMPORARY TABLE IF EXISTS rbac_seed_permissions;
    RESIGNAL;
  END;

  IF (SELECT COUNT(*) FROM yshop_store_shop WHERE deleted = b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'RBAC precheck: expected exactly one store';
  END IF;
  IF EXISTS(SELECT code FROM system_role WHERE deleted=b'0' AND code LIKE 'tavern\_%' GROUP BY code HAVING COUNT(*) > 1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'RBAC precheck: duplicate role code';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'RBAC precheck: dine menu missing';
  END IF;

  START TRANSACTION;
  -- 显式指定排序规则，与基表 utf8mb4_unicode_ci 一致，避免与库默认 utf8mb4_0900_ai_ci 混用报 1267。
  CREATE TEMPORARY TABLE rbac_seed_roles(code VARCHAR(64) PRIMARY KEY, name VARCHAR(30), sort INT, data_scope INT)
    DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
  INSERT INTO rbac_seed_roles VALUES
    ('tavern_owner','店长/老板',10,1), ('tavern_head_bartender','主调',20,5),
    ('tavern_waiter','服务员',30,5), ('tavern_part_time','兼职副调',40,5),
    ('tavern_finance','财务',50,5), ('tavern_admin','管理员',60,1);
  IF EXISTS(SELECT 1 FROM system_role r JOIN rbac_seed_roles s ON r.name=s.name WHERE r.deleted=b'0' AND r.code<>s.code) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'RBAC precheck: role name exists with different code; reconcile manually';
  END IF;
  CREATE TEMPORARY TABLE rbac_new_roles
    DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci AS
    SELECT s.* FROM rbac_seed_roles s WHERE NOT EXISTS(SELECT 1 FROM system_role r WHERE r.code=s.code AND r.deleted=b'0');
  INSERT INTO system_role(name,code,sort,data_scope,data_scope_dept_ids,status,type,remark,creator,updater,deleted)
    SELECT name,code,sort,data_scope,'[]',0,2,'单店业务预置角色','1','1',b'0' FROM rbac_new_roles;

  CREATE TEMPORARY TABLE rbac_seed_permissions(name VARCHAR(50), permission VARCHAR(100))
    DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
  INSERT INTO rbac_seed_permissions VALUES
    ('员工堂食下单','order:dine-order:create'), ('明细制作操作','order:dine-order:production'),
    ('本店配置查询','store:shop:query'), ('本店配置更新','store:shop:update'),
    ('员工加单','order:dine-order:add-items'), ('全店订单查询','order:dine-order:query-all'),
    ('换品与备注','order:dine-order:edit'), ('赠饮申请','order:dine-order:gift-request'),
    ('赠饮批准','order:dine-order:gift-approve'), ('退单审核','order:dine-order:refund'),
    ('上桌操作','order:dine-order:serve'), ('验券记录查询','voucher:history'),
    ('商户收款码配置','order:payment-code:manage');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT s.name,s.permission,3,90,2340,'','','',0,b'1',b'1',b'1','1','1',b'0'
    FROM rbac_seed_permissions s
    WHERE NOT EXISTS(SELECT 1 FROM system_menu m WHERE m.permission=s.permission AND m.deleted=b'0');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '出杯统计（不含工资）','order:production-cups:query',2,25,0,'/production-cups','ep:CoffeeCup',
      'mall/salary/production-cups/index','ProductionCupStatistics',0,b'1',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:production-cups:query' AND deleted=b'0');

  -- 只初始化本次新建角色，已有角色保留原授权，需对照验收矩阵人工核对。
  INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
  SELECT DISTINCT r.id,m.id,'1','1',b'0'
  FROM rbac_new_roles seed JOIN system_role r ON r.code=seed.code AND r.deleted=b'0'
  JOIN system_menu m ON m.deleted=b'0' AND m.status=0
  WHERE
    (seed.code='tavern_owner' AND m.permission NOT LIKE 'system:backup:%')
    OR (seed.code IN ('tavern_head_bartender','tavern_waiter','tavern_part_time') AND m.permission IN ('order:dine-order:create','order:dine-order:query'))
    OR (seed.code IN ('tavern_head_bartender','tavern_waiter') AND m.permission='order:dine-order:add-items')
    OR (seed.code='tavern_head_bartender' AND m.permission IN ('order:dine-order:query-all','order:dine-order:edit','order:dine-order:gift-request','order:dine-order:production','order:dine-order:serve','order:production-cups:query','voucher:query','voucher:history'))
    OR (seed.code='tavern_part_time' AND m.permission IN ('order:dine-order:production','order:dine-order:query-all'))
    OR (seed.code='tavern_waiter' AND m.permission IN ('order:dine-order:serve','voucher:check','voucher:history'))
    OR (seed.code='tavern_finance' AND m.permission IN ('order:dine-order:query','order:dine-order:query-all','order:dine-order:export','order:analysis:query','order:analysis:export','voucher:query','voucher:export','voucher:reconcile'))
    OR (seed.code='tavern_admin' AND (
      m.permission LIKE 'system:user:%' OR m.permission LIKE 'system:role:%' OR m.permission LIKE 'system:operate-log:%'
      OR m.permission IN ('system:permission:assign-user-role','system:permission:assign-role-menu','store:shop:update','store:shop:query','order:payment-code:manage')
      OR m.permission LIKE 'shop:store-product:%' OR m.permission LIKE 'product:category:%'
      OR m.permission LIKE 'product:property:%' OR m.permission LIKE 'shop:store-product-rule:%'
      OR m.id IN (2420,2421)));

  -- 补齐目录祖先，不因为目录可见而增加其兄弟菜单或其他按钮权限。
  WHILE depth < 8 DO
    INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
      SELECT DISTINCT rm.role_id,parent.id,'1','1',b'0'
      FROM system_role_menu rm JOIN system_role r ON r.id=rm.role_id
      JOIN rbac_new_roles seed ON seed.code=r.code
      JOIN system_menu child ON child.id=rm.menu_id
      JOIN system_menu parent ON parent.id=child.parent_id AND parent.deleted=b'0' AND parent.status=0
      WHERE rm.deleted=b'0' AND NOT EXISTS(SELECT 1 FROM system_role_menu old WHERE old.role_id=rm.role_id AND old.menu_id=parent.id AND old.deleted=b'0');
    SET depth=depth+1;
  END WHILE;
  DROP TEMPORARY TABLE rbac_new_roles;
  DROP TEMPORARY TABLE rbac_seed_roles;
  DROP TEMPORARY TABLE rbac_seed_permissions;
  COMMIT;
END$$
CALL migrate_single_store_rbac()$$
DROP PROCEDURE migrate_single_store_rbac$$
DELIMITER ;

-- 验收：六角色；逐项检查 grants，财务不得有 settle，兼职不得有 add-items。
SELECT r.code,r.name,r.status,m.permission FROM system_role r
LEFT JOIN system_role_menu rm ON rm.role_id=r.id AND rm.deleted=b'0'
LEFT JOIN system_menu m ON m.id=rm.menu_id AND m.deleted=b'0'
WHERE r.deleted=b'0' AND r.code LIKE 'tavern\_%' ORDER BY r.sort,m.id;
-- 回退：维护窗口撤销本轮新建角色的账号关联，再按备份主键恢复本轮权限配置；
-- 不整库恢复、不删除订单/收款/审批审计，不回退到缺少服务端鉴权的版本。
