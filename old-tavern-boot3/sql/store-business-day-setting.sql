-- 新增营业日分界配置，营业开始/结束时间继续复用门店运营设置。
-- 发布前在测试库验证；本脚本不重算历史报表和工资。
CREATE TABLE IF NOT EXISTS `yshop_store_business_day_setting` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `business_day_start` varchar(5) NOT NULL DEFAULT '06:00' COMMENT '营业日分界 HH:mm，分界时刻归新营业日',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop` ( `shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店营业日分界设置';
