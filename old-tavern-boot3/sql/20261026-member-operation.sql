-- 会员经营及线下积分兑礼，2026-10-26。
-- 前置：已执行现有会员权益、赠送额度幂等及单店迁移；停应用写入后备份并在独立环境演练。
-- 不连接正式营业库执行；DDL 非事务，失败后检查已完成步骤并重跑。脚本不清零、取整或删除历史积分。
DELIMITER $$
DROP PROCEDURE IF EXISTS precheck_member_operation$$
CREATE PROCEDURE precheck_member_operation()
BEGIN
  IF EXISTS (SELECT 1 FROM yshop_user WHERE (integral IS NULL OR integral < 0 OR integral > 999999999999999 OR integral <> FLOOR(integral))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid historical points: reconcile before migration';
  END IF;
  IF EXISTS (SELECT 1 FROM yshop_user u LEFT JOIN yshop_member_level l ON l.id=u.level_id AND l.deleted=0 WHERE u.deleted=0 AND u.level_id IS NOT NULL AND l.id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Missing historical member level: reconcile before migration';
  END IF;
END$$
CALL precheck_member_operation()$$
DROP PROCEDURE precheck_member_operation$$
DELIMITER ;

-- 历史小数预检通过后扩大容量，整数上限保持在各端可精确表达范围内。
SET @point_ddl=IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_user' AND COLUMN_NAME='integral' AND NUMERIC_PRECISION=15 AND NUMERIC_SCALE=0),
 'SELECT 1','ALTER TABLE yshop_user MODIFY COLUMN integral DECIMAL(15,0) UNSIGNED NOT NULL DEFAULT 0 COMMENT ''到店兑礼积分（整数）''');
PREPARE point_stmt FROM @point_ddl;
EXECUTE point_stmt;
DEALLOCATE PREPARE point_stmt;

CREATE TABLE IF NOT EXISTS yshop_member_operation (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, request_id VARCHAR(40) NOT NULL,
 member_id BIGINT NOT NULL, action VARCHAR(16) NOT NULL, payload TEXT NOT NULL, before_payload TEXT NOT NULL, source_id BIGINT NULL,
 operator_id BIGINT NOT NULL, create_time DATETIME NOT NULL,
 UNIQUE KEY uk_member_operation_request(request_id), KEY idx_member_operation(member_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_member_qualification (
 id BIGINT NOT NULL PRIMARY KEY, level_id BIGINT NULL, level_name VARCHAR(100) NOT NULL,
 discount DECIMAL(6,4) NOT NULL, expire_time DATETIME NULL, operation_id BIGINT NULL, version INT NOT NULL DEFAULT 0,
 KEY idx_qualification_expiry(expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_member_point_log (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, request_id VARCHAR(64) NOT NULL, member_id BIGINT NOT NULL,
 delta BIGINT NOT NULL, before_points BIGINT NOT NULL, after_points BIGINT NOT NULL, remaining BIGINT NOT NULL,
 source_id BIGINT NULL, allocations TEXT NOT NULL, reason VARCHAR(255) NOT NULL, operator_id BIGINT NULL, create_time DATETIME NOT NULL,
 UNIQUE KEY uk_member_point_request(request_id), KEY idx_member_point_lots(member_id,remaining,id), KEY idx_point_source(source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_member_drink_grant (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, member_id BIGINT NOT NULL, config_id BIGINT NOT NULL,
 product_id BIGINT NOT NULL, name VARCHAR(100) NOT NULL, quantity INT NOT NULL, remaining INT NOT NULL,
 expire_time DATETIME NOT NULL, operation_id BIGINT NOT NULL,
 KEY idx_member_drink(member_id,product_id,expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_member_drink_use (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, member_id BIGINT NOT NULL, grant_id BIGINT NOT NULL,
 order_id BIGINT NOT NULL, batch_id BIGINT NULL, gift_item_id BIGINT NULL, request_id VARCHAR(64) NOT NULL, returned INT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_member_drink_request(request_id), KEY idx_drink_use_order(order_id,batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_score_offline_redemption (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, request_id VARCHAR(40) NOT NULL, member_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 title VARCHAR(255) NOT NULL, quantity INT NOT NULL, unit_points INT NOT NULL, total_points BIGINT NOT NULL,
 point_log_id BIGINT NULL, status INT NOT NULL DEFAULT 0 COMMENT '0待交付 1已交付 2已撤销 3已退礼',
 reason VARCHAR(200) NOT NULL, cancel_reason VARCHAR(200) NULL, operator_id BIGINT NOT NULL, delivery_operator_id BIGINT NULL,
 create_time DATETIME NOT NULL, delivery_time DATETIME NULL, restocked TINYINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_offline_redemption_request(request_id), KEY idx_redemption_member(member_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS yshop_score_stock_log (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, product_id BIGINT NOT NULL, redemption_id BIGINT NULL,
 request_id VARCHAR(40) NULL, payload TEXT NULL, quantity INT NOT NULL, reason VARCHAR(200) NOT NULL,
 operator_id BIGINT NOT NULL, create_time DATETIME NOT NULL,
 UNIQUE KEY uk_gift_stock_request(request_id), KEY idx_gift_stock(product_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @member_tag_ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_tag' AND COLUMN_NAME='customer_visible'),
 'SELECT 1', 'ALTER TABLE yshop_member_tag ADD COLUMN customer_visible TINYINT NOT NULL DEFAULT 0 COMMENT ''顾客可见，默认仅店内''');
PREPARE member_tag_stmt FROM @member_tag_ddl;
EXECUTE member_tag_stmt;
DEALLOCATE PREPARE member_tag_stmt;

-- 旧等级只登记为历史资格，不推断历史付费或虚构开通单；折扣取迁移时现有配置快照。
INSERT INTO yshop_member_qualification(id,level_id,level_name,discount,version)
SELECT u.id,l.id,l.name,l.discount,0 FROM yshop_user u JOIN yshop_member_level l ON l.id=u.level_id AND l.deleted=0
WHERE u.deleted=0 AND NOT EXISTS(SELECT 1 FROM yshop_member_qualification q WHERE q.id=u.id);

-- 停用自动等级任务；代码也保留防覆盖保护。
UPDATE infra_job SET status=2 WHERE handler_name='memberLevelJob' AND deleted=0;


-- 新权限默认只给已存在的超级管理员／店长角色，绝不授予 common 或普通员工角色。
INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT p.name,p.permission,3,p.sort,2183,'','',0,b'1',b'1',b'1','1','1',b'0'
FROM (
 SELECT '会员开通与赠送' name,'member:operation:create' permission,20 sort
 UNION ALL SELECT '线下积分兑礼','member:point:redeem',21
 UNION ALL SELECT '积分冲正与退礼','member:point:revoke',22
 UNION ALL SELECT '线下礼品维护','member:point:gift',23
 UNION ALL SELECT '会员退款及权益撤销','member:operation:refund',24
) p WHERE NOT EXISTS(SELECT 1 FROM system_menu m WHERE m.permission=p.permission AND m.deleted=0);
INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
SELECT r.id,m.id,'1','1',b'0' FROM system_role r JOIN system_menu m ON m.permission IN ('member:operation:create','member:point:redeem','member:point:revoke','member:point:gift','member:operation:refund') AND m.deleted=0
WHERE r.code IN ('super_admin','manager') AND r.status=0 AND r.deleted=0
AND NOT EXISTS(SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id AND rm.menu_id=m.id AND rm.deleted=0);
-- 核对实际店长角色，其他代码须由有权限的管理员按实际岗位显式授权。退出并重新登录刷新权限。
SELECT id,name,code FROM system_role WHERE deleted=0 AND status=0;
SELECT COUNT(*) AS invalid_points FROM yshop_user WHERE deleted=0 AND integral IS NOT NULL AND (integral<0 OR integral<>FLOOR(integral));
-- 回退采用前向修复；保留新表及新增订单、积分和审计，禁止旧备份覆盖发布后业务数据。
