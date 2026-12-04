-- 主调出品归属与薪酬日统计。请在部署该版本前执行。
ALTER TABLE `yshop_store_order_cart_info`
  ADD COLUMN `maker_id` bigint DEFAULT NULL COMMENT '出品确认人（主调）',
  ADD COLUMN `made_time` datetime DEFAULT NULL COMMENT '出品确认时间';

CREATE INDEX `idx_order_cart_maker_time` ON `yshop_store_order_cart_info` (`maker_id`, `made_time`);

CREATE TABLE `yshop_bartender_salary_stat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint DEFAULT NULL COMMENT '门店 ID',
  `maker_id` bigint NOT NULL COMMENT '主调用户 ID',
  `stat_date` date NOT NULL COMMENT '营业日',
  `cup_count` int NOT NULL DEFAULT 0 COMMENT '有效出杯数',
  `base_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '基础薪酬',
  `tier_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '阶梯奖金',
  `total_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '当日应发',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bartender_salary_day` (`shop_id`, `maker_id`, `stat_date`),
  KEY `idx_bartender_salary_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主调出杯薪酬日统计';

-- 每天 00:10 重算当月，允许退菜等后续变动自动回算。
INSERT INTO `infra_job` (`id`, `name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `updater`, `deleted`)
VALUES (9010, '主调出杯薪酬统计', 1, 'bartenderSalaryJob', NULL, '0 10 0 * * ?', 1, 60, 0, '1', '1', b'0')
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = VALUES(`status`), `handler_name` = VALUES(`handler_name`), `handler_param` = VALUES(`handler_param`), `cron_expression` = VALUES(`cron_expression`), `deleted` = b'0';
