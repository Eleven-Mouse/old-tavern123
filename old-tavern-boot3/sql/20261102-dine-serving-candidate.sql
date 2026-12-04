-- 逐杯上桌迁移候选，仅供审查；必须等配套服务端完成、独立测试和恢复演练通过后执行。
-- MySQL 8 DDL 隐式提交。先运行 20261102-serving-preflight.sql，备份并校验，停止写入并核对备份。
-- 旧记录一律保持 NULL（未知），不依据当前数量、订单状态或时间自动补写历史；进行中订单须人工核对。
-- 可重复执行：同名列或表存在时不覆盖，执行前后必须人工核对现有结构是否与本文件完全一致。
-- 已产生新数据后禁止删除列/表或直接恢复旧备份覆盖新订单；停写、保留上桌事件并制定前向补偿。
SELECT DATABASE() AS target_database;
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_dine_serving_20261102$$
CREATE PROCEDURE migrate_dine_serving_20261102()
BEGIN
 IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Select target database first'; END IF;
 IF NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='yshop_dine_production') THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing yshop_dine_production';
 END IF;
 IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='yshop_dine_production' AND column_name='served') THEN
  ALTER TABLE yshop_dine_production ADD COLUMN served int DEFAULT NULL COMMENT '已上桌数量；NULL为历史待核对';
 END IF;
END$$
CALL migrate_dine_serving_20261102()$$
DROP PROCEDURE migrate_dine_serving_20261102$$
DELIMITER ;

CREATE TABLE IF NOT EXISTS yshop_dine_serving_event (
 id bigint NOT NULL AUTO_INCREMENT,
 order_id bigint NOT NULL,
 batch_id bigint NOT NULL,
 item_id bigint NOT NULL,
 product_id bigint NOT NULL,
 spec varchar(500) NOT NULL DEFAULT '',
 quantity int NOT NULL,
 operator_id bigint NOT NULL,
 request_id varchar(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 request_hash char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 served_time datetime NOT NULL,
 PRIMARY KEY (id),
 UNIQUE KEY uk_serving_order_request_item (order_id, request_id, item_id),
 KEY idx_serving_request (order_id, request_id),
 KEY idx_serving_item (item_id, id),
 CONSTRAINT chk_serving_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='逐次上桌事实，不因退单或换酒删除';

-- 后验：应无异常数量；NULL 为待核对，不应自动当作零。
SELECT id, order_id, item_id, making, ready, served FROM yshop_dine_production
 WHERE served IS NOT NULL AND (served < 0 OR served > ready);
