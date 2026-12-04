-- 赠送积分期限。前置：20261026-member-operation.sql；停写、备份后先在独立环境演练。
-- 不删除、不清零历史积分；旧来源 expire_time 为 NULL，管理员逐笔补录后才可兑换。
-- DDL 自动提交，支持检查已存在列后重跑；不在本脚本内替历史积分指定期限。
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_member_point_expiry$$
CREATE PROCEDURE migrate_member_point_expiry()
BEGIN
  IF EXISTS (SELECT 1 FROM yshop_user WHERE integral IS NULL OR integral < 0 OR integral <> FLOOR(integral)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid historical points: reconcile before migration';
  END IF;
  IF EXISTS (
    SELECT 1 FROM yshop_user u JOIN (
      SELECT member_id, SUM(remaining) total FROM yshop_member_point_log GROUP BY member_id
    ) p ON p.member_id=u.id WHERE u.integral <> p.total
  ) OR EXISTS (SELECT 1 FROM yshop_member_point_log WHERE remaining < 0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Point balance and source lots disagree: reconcile before migration';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_point_log' AND COLUMN_NAME='expire_time') THEN
    ALTER TABLE yshop_member_point_log ADD COLUMN expire_time DATETIME NULL COMMENT '来源到期时间；空表示待管理员补录';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_point_log' AND COLUMN_NAME='expiry_operator_id') THEN
    ALTER TABLE yshop_member_point_log ADD COLUMN expiry_operator_id BIGINT NULL COMMENT '期限补录管理员';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_point_log' AND COLUMN_NAME='expiry_reason') THEN
    ALTER TABLE yshop_member_point_log ADD COLUMN expiry_reason VARCHAR(200) NULL COMMENT '期限补录原因';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_point_log' AND COLUMN_NAME='expiry_set_time') THEN
    ALTER TABLE yshop_member_point_log ADD COLUMN expiry_set_time DATETIME NULL COMMENT '期限补录时间';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_point_log' AND INDEX_NAME='idx_member_point_expiry') THEN
    ALTER TABLE yshop_member_point_log ADD INDEX idx_member_point_expiry(member_id,expire_time,id);
  END IF;
END$$
CALL migrate_member_point_expiry()$$
DROP PROCEDURE migrate_member_point_expiry$$
DELIMITER ;

-- 执行后核对：保留历史总额与来源；可用积分由有期限且未过期的剩余来源计算。
SELECT u.id, u.integral AS ledger_total,
 COALESCE(SUM(CASE WHEN p.expire_time > NOW() THEN p.remaining ELSE 0 END),0) AS available_points,
 COALESCE(SUM(CASE WHEN p.expire_time IS NULL THEN p.remaining ELSE 0 END),0) AS pending_points
FROM yshop_user u LEFT JOIN yshop_member_point_log p ON p.member_id=u.id
GROUP BY u.id,u.integral;
-- 没有来源流水的历史余额在“整理历史来源”时生成期初记录；以上 pending_points 不含尚未整理的期初。
-- 回退：停止赠分和兑礼写入，保留新增列、索引、补录与到期审计。
-- 不可回退到无期限校验的旧服务恢复兑礼，否则过期/待补录积分会重新可用。
-- 应用回退应保留期限服务或关闭相关入口；不得 DROP 列、删流水或用旧整库备份覆盖新业务。
