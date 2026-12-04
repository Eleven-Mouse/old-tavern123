-- 持久化运营提醒：每个订单和提醒类型在同一租户内仅保留一条记录。
CREATE TABLE IF NOT EXISTS `yshop_operation_reminder` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `order_id` bigint NOT NULL,
  `reminder_key` varchar(80) NOT NULL,
  `type` varchar(32) NOT NULL,
  `title` varchar(64) NOT NULL,
  `content` varchar(255) NOT NULL,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0未读 1已读 2已处理 3已关闭',
  `trigger_time` datetime NOT NULL,
  `handler_id` bigint DEFAULT NULL,
  `handle_remark` varchar(200) DEFAULT NULL,
  `handle_time` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reminder` ( `reminder_key`),
  KEY `idx_shop_status_time` (`shop_id`, `status`, `trigger_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店运营提醒';
