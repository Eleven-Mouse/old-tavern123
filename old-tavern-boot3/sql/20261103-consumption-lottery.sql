-- 消费抽奖候选迁移：仅建表，不回填历史订单，不推测历史顾客身份。
-- 在独立测试环境先核对表名、记录数、订单收款数据，完成备份与恢复演练；停写后执行。
-- 先执行 20261102-permanent-promotion-gift.sql，再执行本脚本，最后部署应用；尚未执行迁移时不可启动新版本。
-- 与支持本表的后端一起部署；本脚本可重复执行，若同名表已存在须先核对结构。
-- 回退时保留发布后的抽奖、权益和订单数据，禁止简单删表；先停写并制定数据迁移或补偿方案。
-- 预检返回同名表时，须人工核对结构并用 COUNT(*) 核对实际行数；TABLE_ROWS 为 InnoDB 估算值。
-- 不得依靠 IF NOT EXISTS 掩盖结构不匹配。
SELECT TABLE_NAME, TABLE_ROWS FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('yshop_consumption_lottery_order', 'yshop_consumption_lottery_entry');
-- 记录执行前已到账堂食订单数量及金额，迁移后与备份核对；不得清空或改写历史数据。
SELECT COUNT(*) AS paid_order_count, COALESCE(SUM(payable_amount), 0) AS recorded_payable_total
FROM yshop_store_order WHERE dine_type = 1 AND paid = 1 AND deleted = 0;
CREATE TABLE IF NOT EXISTS yshop_consumption_lottery_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  received_amount DECIMAL(12,2) NOT NULL,
  customer_count INT NOT NULL,
  threshold_amount DECIMAL(12,2) NOT NULL,
  confirmed_at DATETIME(6) NOT NULL,
  deadline_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id), UNIQUE KEY uk_consumption_lottery_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='到账时抽奖资格快照';
CREATE TABLE IF NOT EXISTS yshop_consumption_lottery_entry (
  id BIGINT NOT NULL AUTO_INCREMENT,
  lottery_order_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  qualified TINYINT NOT NULL,
  prize_amount DECIMAL(10,2) DEFAULT NULL,
  drawn_at DATETIME(6) DEFAULT NULL,
  grant_status VARCHAR(16) NOT NULL DEFAULT 'NONE',
  gift_id BIGINT DEFAULT NULL,
  grant_log_id BIGINT DEFAULT NULL,
  grant_error VARCHAR(500) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_consumption_lottery_member (order_id, member_id),
  UNIQUE KEY uk_consumption_lottery_gift (gift_id),
  KEY idx_consumption_lottery_member_time (member_id, id),
  KEY idx_consumption_lottery_grant (grant_status, id),
  KEY idx_consumption_lottery_snapshot (lottery_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按顾客记录抽奖结果与奖励发放';
