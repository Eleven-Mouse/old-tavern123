-- 整桌结算为增量表；不删除订单，不执行收款或历史数据回填。
CREATE TABLE IF NOT EXISTS `yshop_dine_settlement` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `settlement_no` varchar(32) NOT NULL,
  `request_id` varchar(64) NOT NULL,
  `shop_id` bigint NOT NULL,
  `table_id` bigint NOT NULL,
  `table_session_id` bigint NOT NULL,
  `session_hash` varchar(64) NOT NULL,
  `active_key` varchar(64) DEFAULT NULL,
  `status` varchar(24) NOT NULL,
  `pay_type` varchar(16) NOT NULL,
  `channel` varchar(32) DEFAULT NULL,
  `amount` decimal(12,2) NOT NULL,
  `paid_time` datetime DEFAULT NULL,
  `operator_id` bigint DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_no` (`settlement_no`),
  UNIQUE KEY `uk_settlement_request` (`request_id`),
  UNIQUE KEY `uk_settlement_active` (`active_key`),
  KEY `idx_settlement_table` (`table_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='堂食整桌结算单';

CREATE TABLE IF NOT EXISTS `yshop_dine_settlement_line` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `settlement_id` bigint NOT NULL,
  `order_id` bigint NOT NULL,
  `order_version` int NOT NULL,
  `amount` decimal(12,2) NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_order` (`settlement_id`,`order_id`),
  KEY `idx_settlement_line_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='整桌结算金额分配及冻结版本';
