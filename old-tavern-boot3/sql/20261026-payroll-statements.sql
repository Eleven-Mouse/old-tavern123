-- 工资对账闭环。MySQL 8；先备份菜单、角色菜单、出勤及薪酬相关表。
-- 前置：单店迁移、20261025-single-store-rbac.sql、work-payroll-admin.sql、dine-accounting-facts.sql、social-reward.sql。
-- 先在独立环境预检/演练。DDL隐式提交，不能靠ROLLBACK回退建表；重复执行不清数据、不重置人工授权。
-- 回退：保留全部新增工资和发放记录，停止新写入口后回退应用；不得DROP表或恢复旧备份覆盖新增订单。

-- payroll-statements-schema:start
CREATE TABLE IF NOT EXISTS yshop_payroll_profile (
  id bigint NOT NULL AUTO_INCREMENT, shop_id bigint NOT NULL, employee_id bigint NOT NULL,
  effective_from date NOT NULL, hourly_pay bit(1) NOT NULL, cup_bonus bit(1) NOT NULL, reason varchar(500) NOT NULL,
  creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0', PRIMARY KEY(id), UNIQUE KEY uk_payroll_profile(shop_id,employee_id,effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='明确计薪资格，不从角色推断历史';

CREATE TABLE IF NOT EXISTS yshop_payroll_statement (
  id bigint NOT NULL AUTO_INCREMENT, shop_id bigint NOT NULL, employee_id bigint NOT NULL, employee_name varchar(100) NOT NULL,
  stat_month varchar(7) NOT NULL, revision int NOT NULL, status varchar(16) NOT NULL, version int NOT NULL DEFAULT 0,
  fingerprint varchar(64) NOT NULL, snapshot mediumtext NOT NULL,
  base_amount decimal(14,2) NOT NULL, tier_amount decimal(14,2) NOT NULL,
  reward_amount decimal(14,2) NOT NULL, total_amount decimal(14,2) NOT NULL,
  generated_by bigint NOT NULL, approved_by bigint DEFAULT NULL,
  creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0', PRIMARY KEY(id), UNIQUE KEY uk_payroll_revision(shop_id,employee_id,stat_month,revision),
  KEY idx_payroll_employee(shop_id,employee_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='完整营业日累计核算的本期差额，冻结后不可改写';

CREATE TABLE IF NOT EXISTS yshop_payroll_reward_source (
  reward_id bigint NOT NULL, statement_id bigint NOT NULL, PRIMARY KEY(reward_id), KEY idx_payroll_reward_statement(statement_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审核通过奖励唯一结算占用，不删除';

CREATE TABLE IF NOT EXISTS yshop_payroll_entry (
  id bigint NOT NULL AUTO_INCREMENT, statement_id bigint NOT NULL, operator_id bigint NOT NULL,
  action varchar(24) NOT NULL, reason varchar(500) NOT NULL, amount decimal(14,2) DEFAULT NULL,
  paid_date date DEFAULT NULL, reference varchar(200) DEFAULT NULL, request_id varchar(64) DEFAULT NULL,
  reversed_entry_id bigint DEFAULT NULL,
  creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0', PRIMARY KEY(id), UNIQUE KEY uk_payroll_request(request_id),
  UNIQUE KEY uk_payroll_reversal(reversed_entry_id), KEY idx_payroll_entry(statement_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='核对审计与人工发放追加记录，冲正不删除原记录';
-- payroll-statements-schema:end

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_payroll_menus$$
CREATE PROCEDURE migrate_payroll_menus()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  IF (SELECT COUNT(*) FROM yshop_store_shop WHERE deleted=b'0')<>1
    OR NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2386 AND deleted=b'0')
    OR NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0')
    OR (SELECT COUNT(*) FROM system_menu WHERE permission='order:production-cups:query' AND deleted=b'0')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Payroll menu precheck failed: check single store, salary and production menus';
  END IF;
  START TRANSACTION;
  -- 只保留原查询权限，不再提供独立统计页面，也不授予工资查询权限。
  UPDATE system_menu SET name='出品记录查询',type=3,parent_id=2340,path='',icon='',component='',component_name=NULL,visible=b'0'
    WHERE permission='order:production-cups:query' AND component='mall/salary/production-cups/index' AND type=2 AND deleted=b'0';
  UPDATE system_menu root LEFT JOIN system_menu child ON child.parent_id=root.id
    AND child.type IN (1,2) AND child.status=0 AND child.visible=b'1' AND child.deleted=b'0'
    SET root.visible=b'0'
    WHERE root.path='/production' AND root.component_name='ProductionRoot' AND root.deleted=b'0' AND child.id IS NULL;
  UPDATE system_menu SET name='薪酬报表' WHERE id=2386 AND deleted=b'0';
  UPDATE system_menu SET name='出杯与工资' WHERE id=2387 AND deleted=b'0';
  UPDATE system_menu SET name='员工业绩' WHERE id=2388 AND deleted=b'0';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '出勤与时薪','salary:attendance:manage',2,4,2386,'attendance','ep:Clock','mall/salary/attendance/index','PayrollAttendance',0,b'1',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE component='mall/salary/attendance/index' AND deleted=b'0');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '活动奖励','social:reward:query',2,4,2386,'activities','ep:Present','mall/salary/activities/index','PayrollActivities',0,b'0',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE component='mall/salary/activities/index' AND deleted=b'0');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT '发放记录','salary:report:query',2,5,2386,'payments','ep:Money','mall/salary/payments/index','PayrollPayments',0,b'0',b'1',b'1','1','1',b'0'
    WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE component='mall/salary/payments/index' AND deleted=b'0');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,status,visible,keep_alive,always_show,creator,updater,deleted)
    SELECT s.name,s.permission,3,90,IF(s.permission='salary:self:query',2340,2387),'','','',0,b'1',b'1',b'1','1','1',b'0'
    FROM (SELECT '工资单生成' name,'salary:statement:manage' permission UNION ALL SELECT '工资单审核','salary:statement:approve'
      UNION ALL SELECT '工资发放登记','salary:payment:manage' UNION ALL SELECT '本人业绩与薪酬','salary:self:query') s
    WHERE NOT EXISTS(SELECT 1 FROM system_menu m WHERE m.permission=s.permission AND m.deleted=b'0');
  COMMIT;
END$$
CALL migrate_payroll_menus()$$
DROP PROCEDURE migrate_payroll_menus$$
DELIMITER ;

-- 新权限、出勤/活动/发放页面由管理员逐项配置，不自动扩大既有角色授权。
-- 对账前核对：新版工资已启用、员工资格/时薪/出勤已维护；独立环境验证来源并发与唯一约束。
-- 部署后清理权限缓存并重新登录。已执行旧版菜单迁移的库另执行20261027-remove-production-cups-menu.sql。

-- 三入口菜单收拢见20261027-simplify-salary-menus.sql；已部署旧版须补执行该增量。
