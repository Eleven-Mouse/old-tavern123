-- 经营报表成本快照与实际出品事件；不回填历史成本，不覆盖已发工资。
CREATE TABLE IF NOT EXISTS `yshop_dine_item_snapshot` (
  `item_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  `spec` varchar(255) DEFAULT NULL,
  `unit_cost` decimal(18,4) DEFAULT NULL COMMENT '销售SKU原料成本，NULL表示未知，0保留商品配置零值',
  `inherited_output` int NOT NULL DEFAULT 0 COMMENT '从其他明细迁入且已有事件覆盖的出品数量，不重复计薪',
  `category_id` varchar(255) DEFAULT NULL,
  `unit_name` varchar(64) DEFAULT NULL COMMENT '销售单位快照，杯才计薪',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='堂食当前有效明细的销售成本和单位快照';

CREATE TABLE IF NOT EXISTS `yshop_dine_production_event` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `order_id` bigint NOT NULL, `item_id` bigint NOT NULL,
  `product_id` bigint NOT NULL, `spec` varchar(255) DEFAULT NULL,
  `maker_id` bigint NOT NULL, `quantity` int NOT NULL,
  `unit_name` varchar(64) DEFAULT NULL,
  `completed_time` datetime(6) NOT NULL,
  `business_date` date NOT NULL COMMENT '出品时计算的营业日，后改设置不重写',
  `day_start` varchar(5) NOT NULL COMMENT '出品时营业日分界快照',
  `request_key` char(64) NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_output_request` (`order_id`,`item_id`,`request_key`),
  KEY `idx_shop_day_maker` (`shop_id`,`business_date`,`maker_id`),
  KEY `idx_item` (`item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实际完成的出品劳动事件，不因退菜换酒删除';
