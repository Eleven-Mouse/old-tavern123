-- 上线前仅可配置已核验归属经营商户的收款码；无配置时页面不允许确认扫码收款。
-- code_url 存 JSON 数组字符串（不限张数，如 ["url1","url2"]），兼容历史单张裸 URL；
-- 存量旧表（varchar(1024)）需另执行 20261108-offline-payment-code-multi-image.sql 加宽到 text。
CREATE TABLE IF NOT EXISTS `yshop_store_offline_payment_code` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `code_url` text NOT NULL COMMENT '收款码图片地址 JSON 数组（不限张数），兼容历史单张 URL',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop_id` (`shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店线下商户收款码';
