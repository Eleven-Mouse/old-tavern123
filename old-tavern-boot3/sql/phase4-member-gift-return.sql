-- 先迁移后发布；只新增分摊/返还表，不补造历史扣减来源，不操作资金余额。
CREATE TABLE IF NOT EXISTS `yshop_member_gift_usage` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `order_id` bigint NOT NULL, `gift_id` bigint NOT NULL,
  `amount` decimal(10,2) NOT NULL, `expire_time` datetime NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_gift_usage_order_source` (`order_id`, `gift_id`),
  KEY `idx_gift_usage_member_order` (`member_id`, `order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单促销权益原始扣减分摊';

CREATE TABLE IF NOT EXISTS `yshop_member_gift_return` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `order_id` bigint NOT NULL,
  `amount` decimal(10,2) NOT NULL,
  `usable_amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `expired_amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0处理中 1已返还 2待人工核对',
  `reason` varchar(200) DEFAULT NULL, `operator_id` bigint DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_gift_return_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='取消订单促销权益返还与人工核对';
