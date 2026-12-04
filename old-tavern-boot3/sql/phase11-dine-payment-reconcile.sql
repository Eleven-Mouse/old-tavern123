-- 存量待支付订单不猜测支付渠道；必须核实原渠道后才能查单和关单。
SET @schema_name = DATABASE();
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'online_pay_channel') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `online_pay_channel` varchar(32) DEFAULT NULL COMMENT ''堂食线上支付渠道快照''', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'online_pay_session_hash') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `online_pay_session_hash` varchar(64) DEFAULT NULL COMMENT ''付款桌台凭证摘要，仅核对本单支付结果''', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
