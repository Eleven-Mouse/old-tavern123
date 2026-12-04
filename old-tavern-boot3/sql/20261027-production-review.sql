-- 出品核对：先在独立测试库预检、备份并演练恢复；不自动修正任何出品数据。
-- 预检：核对异常记录数量及来源，必要时限定 shop_id、maker_id、订单号。
-- SELECT shop_id, maker_id, business_date, day_start, unit_name, SUM(quantity) AS quantity
-- FROM yshop_dine_production_event WHERE deleted=b'0'
-- AND (unit_name IS NULL OR TRIM(unit_name)='' OR day_start<>'06:00')
-- GROUP BY shop_id, maker_id, business_date, day_start, unit_name;
-- 使用前备份 yshop_dine_production_event、yshop_payroll_statement、system_menu、system_role_menu。
-- 脚本可重复执行；新增权限不自动授权。执行后由管理员按岗位授权并刷新权限缓存。
-- 回退时先停止更正入口，保留事件及审计表，按审计记录核对工资补差；禁止整库恢复覆盖新订单。

DELIMITER $$
DROP PROCEDURE IF EXISTS precheck_production_review$$
CREATE PROCEDURE precheck_production_review()
BEGIN
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production review precheck failed: order menu 2340 missing';
  END IF;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission='order:production-cups:correct' AND deleted=b'0') > 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production review precheck failed: duplicate correction permission';
  END IF;
END$$
CALL precheck_production_review()$$
DROP PROCEDURE precheck_production_review$$
DELIMITER ;

CREATE TABLE IF NOT EXISTS `yshop_dine_production_correction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `event_id` bigint NOT NULL,
  `shop_id` bigint NOT NULL,
  `operator_id` bigint NOT NULL,
  `request_id` varchar(64) NOT NULL,
  `source_version` char(64) NOT NULL,
  `reason` varchar(255) NOT NULL,
  `before_data` text NOT NULL,
  `after_data` text NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_production_correction_event` (`event_id`),
  UNIQUE KEY `uk_production_correction_request` (`request_id`),
  KEY `idx_production_correction_shop` (`shop_id`,`event_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出品异常核对更正审计';

INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '出品异常更正','order:production-cups:correct',3,90,2340,'','','',0,b'1',b'1',b'1','1','1',b'0'
WHERE EXISTS(SELECT 1 FROM system_menu WHERE id=2340 AND deleted=b'0')
AND NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:production-cups:correct' AND deleted=b'0');
-- 若查询结果不为1，检查订单菜单2340与已有同名权限后停止部署。
SELECT COUNT(*) AS correction_permission_count FROM system_menu WHERE permission='order:production-cups:correct' AND deleted=b'0';
