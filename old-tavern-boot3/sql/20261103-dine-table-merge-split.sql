-- 主订单批次并桌/分桌增量迁移。仅在独立环境完成预检、备份和恢复演练后执行。
-- MySQL 8；DDL 会隐式提交。脚本可重复执行，不回写或删除历史订单。
SELECT DATABASE() AS target_database;

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_dine_table_merge_split$$
CREATE PROCEDURE migrate_dine_table_merge_split()
BEGIN
 IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Select target database first'; END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
   AND table_name='yshop_store_order' AND column_name='merged_into_order_id') THEN
  ALTER TABLE yshop_store_order ADD COLUMN merged_into_order_id bigint DEFAULT NULL
   COMMENT '并桌源主单指向目标主单';
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
   AND table_name='yshop_store_order' AND index_name='idx_dine_merged_order') THEN
  ALTER TABLE yshop_store_order ADD INDEX idx_dine_merged_order(merged_into_order_id);
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
   AND table_name='yshop_store_order_cart_info' AND column_name='split_source_item_id') THEN
  ALTER TABLE yshop_store_order_cart_info ADD COLUMN split_source_item_id bigint DEFAULT NULL
   COMMENT '部分分桌生成明细的原明细ID';
 END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
   AND table_name='yshop_store_order_cart_info' AND index_name='idx_split_source_item') THEN
  ALTER TABLE yshop_store_order_cart_info ADD INDEX idx_split_source_item(split_source_item_id);
 END IF;
END$$
CALL migrate_dine_table_merge_split()$$
DROP PROCEDURE migrate_dine_table_merge_split$$
DELIMITER ;

-- 后验：已并入主单不得仍处于活动状态；拆分来源必须存在。
SELECT id,merged_into_order_id,order_state FROM yshop_store_order
 WHERE merged_into_order_id IS NOT NULL AND order_state<>-30;
SELECT i.id,i.split_source_item_id FROM yshop_store_order_cart_info i
 LEFT JOIN yshop_store_order_cart_info s ON s.id=i.split_source_item_id
 WHERE i.split_source_item_id IS NOT NULL AND s.id IS NULL;

-- 回退：新功能产生数据后保留列和审计关系，关闭并桌/分桌入口并使用兼容版本处理；不得删除新业务事实。
