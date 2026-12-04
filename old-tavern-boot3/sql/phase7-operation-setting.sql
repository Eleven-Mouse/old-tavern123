-- 门店运营设置：仅保存营业时间和提醒偏好，不保存支付或第三方平台密钥。
CREATE TABLE IF NOT EXISTS `yshop_store_operation_setting` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `opening_time` varchar(5) NOT NULL DEFAULT '10:00',
  `closing_time` varchar(5) NOT NULL DEFAULT '22:00',
  `order_reminder_enabled` bit NOT NULL DEFAULT b'1',
  `backup_reminder_enabled` bit NOT NULL DEFAULT b'1',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop_id` (`shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店运营设置';
