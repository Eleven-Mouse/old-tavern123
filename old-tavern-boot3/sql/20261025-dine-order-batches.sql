-- 堂食主订单/批次增量迁移：仅在完成备份、预检与恢复演练后执行。
-- 不回填或合并旧订单。新模型上线前先完成旧会话和待交请求。
-- MySQL 8；DDL会隐式提交。可重复执行。新模型产生数据后禁止删除表回退。
SELECT DATABASE() AS target_database;
SELECT table_id, table_session_id, COUNT(*) AS active_orders FROM yshop_store_order
 WHERE dine_type=1 AND paid=0 AND order_state BETWEEN 10 AND 60
 GROUP BY table_id,table_session_id;

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_dine_batches$$
CREATE PROCEDURE migrate_dine_batches()
BEGIN
 IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Select target database first'; END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_store_order' AND column_name='dine_model') THEN
  ALTER TABLE yshop_store_order ADD COLUMN dine_model int DEFAULT NULL COMMENT '2=主订单批次模型，null=历史模型';
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_store_order_cart_info' AND column_name='batch_id') THEN
  ALTER TABLE yshop_store_order_cart_info ADD COLUMN batch_id bigint DEFAULT NULL, ADD INDEX idx_dine_batch(batch_id);
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_store_order_cart_info' AND column_name='served_time') THEN
  ALTER TABLE yshop_store_order_cart_info ADD COLUMN served_time datetime DEFAULT NULL;
 END IF;
 IF EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='yshop_dine_order_batch') AND NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_dine_order_batch' AND column_name='submitted_items') THEN
  ALTER TABLE yshop_dine_order_batch ADD COLUMN submitted_items longtext DEFAULT NULL;
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_store_order' AND column_name='active_dine_session') THEN
  ALTER TABLE yshop_store_order ADD COLUMN active_dine_session varchar(100) GENERATED ALWAYS AS
   (CASE WHEN dine_model=2 AND paid=0 AND order_state BETWEEN 10 AND 60 AND deleted=0 THEN CONCAT(shop_id,':',table_session_id) ELSE NULL END) STORED,
   ADD UNIQUE INDEX uk_active_dine_session(active_dine_session);
 END IF;
END$$
CALL migrate_dine_batches()$$
DROP PROCEDURE migrate_dine_batches$$
DELIMITER ;

CREATE TABLE IF NOT EXISTS yshop_dine_order_batch (
 id bigint NOT NULL AUTO_INCREMENT,
 order_id bigint NOT NULL, batch_no int NOT NULL,
 request_id varchar(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 request_hash varchar(64) NOT NULL, table_id bigint NOT NULL, session_hash varchar(64) NOT NULL,
 member_id bigint NOT NULL DEFAULT 0, operator_id bigint NOT NULL DEFAULT 0, channel varchar(20) NOT NULL,
 remark varchar(200) DEFAULT NULL, submitted_items longtext DEFAULT NULL, state int NOT NULL DEFAULT 10,
 original_amount decimal(12,2) NOT NULL, discount_rate decimal(8,6) NOT NULL DEFAULT 1,
 coupon_id int DEFAULT NULL, coupon_amount decimal(12,2) NOT NULL DEFAULT 0,
 gift_amount decimal(12,2) NOT NULL DEFAULT 0, payable_amount decimal(12,2) DEFAULT NULL, manual_discount decimal(12,2) NOT NULL DEFAULT 0,
 attribution_id bigint DEFAULT NULL, attribution_employee_id bigint DEFAULT NULL, business_date date DEFAULT NULL,
 create_time datetime NOT NULL, served_time datetime DEFAULT NULL,
 PRIMARY KEY(id), UNIQUE KEY uk_dine_batch_request(request_id), UNIQUE KEY uk_dine_batch_number(order_id,batch_no),
 KEY idx_dine_batch_member(member_id,order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='点单批次，不独立生成业务订单';

CREATE TABLE IF NOT EXISTS yshop_member_batch_gift_usage (
 id bigint NOT NULL AUTO_INCREMENT, member_id bigint NOT NULL, order_id bigint NOT NULL,
 batch_id bigint NOT NULL, gift_id bigint NOT NULL,
 amount decimal(12,2) NOT NULL, returned_amount decimal(12,2) NOT NULL DEFAULT 0, expire_time datetime NOT NULL,
 PRIMARY KEY(id), UNIQUE KEY uk_batch_gift_source(batch_id,gift_id), KEY idx_batch_gift_order(order_id,member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='批次促销权益原始来源及累计返还；禁止删除历史';

-- 后验：均应返回零行；与备份中的旧订单数、实收合计逐项核对。
SELECT order_id,batch_no,COUNT(*) FROM yshop_dine_order_batch GROUP BY order_id,batch_no HAVING COUNT(*)>1;
SELECT id FROM yshop_member_batch_gift_usage WHERE returned_amount<0 OR returned_amount>amount;
-- 回退：尚未生成新模型数据时可仅回退应用，保留兼容列和空表；已生成新单时保留能识别批次的应用，关闭提交入口并人工点单，不删除新单。
