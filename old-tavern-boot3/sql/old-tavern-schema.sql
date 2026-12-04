-- 旧约酒馆部署增量建表脚本（MySQL 8.0+）
--
-- 使用方式：先导入基座初始化脚本 yixiang-drink-open.sql，再在目标数据库中执行本文件。
-- 本文件只创建本项目新增的业务表、补齐代码依赖的字段和索引；不写入菜单、角色、任务、
-- 演示数据或任何第三方密钥。可重复执行，不会删除或覆盖已有业务数据。
--
-- 执行示例：mysql -u <user> -p <database> < old-tavern-schema.sql

SET NAMES utf8mb4;

-- ============================================================================
-- 1. 桌台与堂食
-- ============================================================================

CREATE TABLE IF NOT EXISTS `yshop_table` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '桌台 ID',
  `shop_id` bigint NOT NULL DEFAULT 1 COMMENT '门店 ID',
  `table_code` varchar(20) NOT NULL COMMENT '桌号',
  `area_name` varchar(32) DEFAULT '' COMMENT '区域名称',
  `qr_token` varchar(64) NOT NULL COMMENT '桌码令牌',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0空台/1已开台/2已下单/3制作中/4部分上桌/5待结账/6已结账',
  `current_order_id` bigint DEFAULT NULL COMMENT '当前关联订单 ID',
  `opened_time` datetime DEFAULT NULL COMMENT '开台时间',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_qr_token` (`qr_token`),
  UNIQUE KEY `uk_shop_code` (`shop_id`, `table_code`),
  KEY `idx_shop_status` (`shop_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台管理';

CREATE TABLE IF NOT EXISTS `yshop_table_session` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '会话 ID',
  `table_id` bigint NOT NULL COMMENT '桌台 ID',
  `session_token` varchar(64) NOT NULL COMMENT '短期桌台会话令牌',
  `order_id` bigint DEFAULT NULL COMMENT '关联订单 ID',
  `expire_time` datetime NOT NULL COMMENT '令牌过期时间',
  `closed_time` datetime DEFAULT NULL COMMENT '清台时间',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session_token` (`session_token`),
  KEY `idx_table_open` (`table_id`, `closed_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台短期会话';

CREATE TABLE IF NOT EXISTS `yshop_table_business_session` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '营业会话 ID',
  `table_id` bigint NOT NULL COMMENT '当前桌台 ID',
  `shop_id` bigint NOT NULL COMMENT '门店 ID',
  `table_code` varchar(20) NOT NULL COMMENT '开台桌号快照',
  `primary_order_id` bigint DEFAULT NULL COMMENT '当前主订单 ID',
  `merged_into_id` bigint DEFAULT NULL COMMENT '并入目标营业会话 ID',
  `opened_time` datetime NOT NULL COMMENT '营业开始时间',
  `closed_time` datetime DEFAULT NULL COMMENT '营业结束时间',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_table_open` (`table_id`, `closed_time`),
  KEY `idx_shop_open` (`shop_id`, `closed_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台营业会话';

CREATE TABLE IF NOT EXISTS `yshop_table_operation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '操作 ID',
  `request_id` varchar(64) NOT NULL COMMENT '幂等请求号',
  `operator_id` bigint NOT NULL COMMENT '操作人 ID',
  `request_data` json NOT NULL COMMENT '原始请求',
  `action` varchar(16) NOT NULL COMMENT 'CHANGE/MERGE/SPLIT',
  `source_table_id` bigint NOT NULL COMMENT '源桌台 ID',
  `target_table_id` bigint NOT NULL COMMENT '目标桌台 ID',
  `reason` varchar(200) NOT NULL COMMENT '操作原因',
  `before_data` json NOT NULL COMMENT '操作前快照',
  `after_data` json NOT NULL COMMENT '操作后快照',
  `result_order_id` bigint DEFAULT NULL COMMENT '结果订单 ID',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  KEY `idx_source_target` (`source_table_id`, `target_table_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台换并分操作审计';

CREATE TABLE IF NOT EXISTS `yshop_table_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '日志 ID',
  `table_id` bigint NOT NULL COMMENT '桌台 ID',
  `action` tinyint NOT NULL COMMENT '1开台/2换桌/3并桌/4分桌/5清台/6重置桌码',
  `from_table_id` bigint DEFAULT NULL COMMENT '源桌台 ID',
  `order_id` bigint DEFAULT NULL COMMENT '关联订单 ID',
  `operator_id` bigint DEFAULT NULL COMMENT '操作人 ID',
  `reason` varchar(200) DEFAULT '' COMMENT '原因',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime DEFAULT NULL,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime DEFAULT NULL,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_table_id` (`table_id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台操作日志';

CREATE TABLE IF NOT EXISTS `yshop_dine_request` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL COMMENT '客户端幂等键',
  `table_id` bigint NOT NULL COMMENT '提交时桌台 ID',
  `operation` varchar(16) NOT NULL COMMENT '操作类型',
  `order_id` varchar(64) DEFAULT NULL COMMENT '首次提交成功后的订单号',
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dine_request_id` (`request_id`),
  KEY `idx_dine_request_created` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='堂食顾客提交幂等记录';

-- ============================================================================
-- 2. 第三方验券（密钥仅保存密文，脚本不预置任何平台账号）
-- ============================================================================

CREATE TABLE IF NOT EXISTS `yshop_voucher_check` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `voucher_code` varchar(64) NOT NULL,
  `platform` varchar(20) NOT NULL,
  `product_name` varchar(100) DEFAULT '',
  `voucher_amount` decimal(10,2) NOT NULL,
  `used_amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0未核销/1部分/2已核销/3过期/4取消/5待验证',
  `order_id` bigint DEFAULT NULL,
  `table_code` varchar(20) DEFAULT NULL,
  `checker_id` bigint DEFAULT NULL,
  `check_time` datetime DEFAULT NULL,
  `verify_status` tinyint NOT NULL DEFAULT 0 COMMENT '0待验证/1已验证/2失败',
  `verify_time` datetime DEFAULT NULL,
  `expire_time` datetime DEFAULT NULL,
  `cancel_reason` varchar(200) DEFAULT NULL,
  `import_batch_no` varchar(32) DEFAULT NULL,
  `version` int NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime DEFAULT NULL,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime DEFAULT NULL,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_voucher_code` (`voucher_code`),
  KEY `idx_platform_status` (`platform`, `status`),
  KEY `idx_check_time` (`check_time`),
  KEY `idx_checker_id` (`checker_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='验券主档';

CREATE TABLE IF NOT EXISTS `yshop_voucher_redeem_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `voucher_check_id` bigint NOT NULL,
  `order_id` bigint DEFAULT NULL,
  `table_session_id` bigint DEFAULT NULL,
  `action` tinyint NOT NULL COMMENT '1预校验/2核销/3撤销/4补验证/5待核对登记（未抵扣）',
  `amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `before_status` tinyint NOT NULL,
  `after_status` tinyint NOT NULL,
  `operator_id` bigint DEFAULT NULL,
  `reason` varchar(200) DEFAULT NULL,
  `platform_request_id` varchar(64) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime DEFAULT NULL,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime DEFAULT NULL,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_redeem_request` (`platform_request_id`),
  KEY `idx_voucher_action` (`voucher_check_id`, `action`),
  KEY `idx_order_id` (`order_id`),
  KEY `idx_session_id` (`table_session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='验券核销流水';

CREATE TABLE IF NOT EXISTS `yshop_voucher_product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `platform` varchar(20) NOT NULL,
  `platform_product_id` varchar(64) NOT NULL,
  `product_name` varchar(100) NOT NULL,
  `voucher_amount` decimal(10,2) NOT NULL,
  `sale_price` decimal(10,2) DEFAULT NULL,
  `sync_time` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime DEFAULT NULL,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime DEFAULT NULL,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_product` (`platform`, `platform_product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='券商品同步表';

CREATE TABLE IF NOT EXISTS `yshop_voucher_platform_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `platform` varchar(20) NOT NULL,
  `merchant_id` varchar(64) DEFAULT NULL,
  `app_id` varchar(128) DEFAULT NULL,
  `secret_ciphertext` varchar(1024) DEFAULT NULL COMMENT '仅密文，禁止导出或响应',
  `enabled` tinyint NOT NULL DEFAULT 0,
  `last_sync_time` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime DEFAULT NULL,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime DEFAULT NULL,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop_platform` (`shop_id`, `platform`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='第三方验券配置';

-- ============================================================================
-- 3. 会员权益（促销权益，不是储值资金，不支持充值、提现或转赠）
-- ============================================================================

CREATE TABLE IF NOT EXISTS `yshop_member_level` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(32) NOT NULL,
  `level` tinyint NOT NULL,
  `icon` varchar(255) DEFAULT NULL,
  `upgrade_condition` varchar(255) DEFAULT NULL,
  `discount` decimal(3,2) NOT NULL DEFAULT 1.00,
  `remark` varchar(255) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_member_level` (`level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员等级';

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

CREATE TABLE IF NOT EXISTS `yshop_member_gift` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `amount` decimal(10,2) NOT NULL,
  `remain_amount` decimal(10,2) NOT NULL, `source` tinyint NOT NULL,
  `benefit_config_id` bigint DEFAULT NULL, `grant_date` date DEFAULT NULL,
  `reason` varchar(200) NOT NULL, `expire_time` datetime NOT NULL,
  `status` tinyint NOT NULL DEFAULT 0, `reminded` tinyint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), KEY `idx_member_gift_member` (`member_id`), KEY `idx_member_gift_expire` (`expire_time`, `status`),
  UNIQUE KEY `uk_member_gift_auto` (`member_id`, `benefit_config_id`, `grant_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员促销权益额度（非储值）';

CREATE TABLE IF NOT EXISTS `yshop_member_benefit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `benefit_type` tinyint NOT NULL,
  `order_id` bigint DEFAULT NULL, `benefit_config_id` bigint DEFAULT NULL,
  `drink_redeem_order_id` bigint DEFAULT NULL, `value` varchar(64) DEFAULT NULL,
  `operator_id` bigint DEFAULT NULL, `remark` varchar(200) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`), KEY `idx_benefit_member` (`member_id`),
  UNIQUE KEY `uk_benefit_drink_order` (`drink_redeem_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员权益流水';

CREATE TABLE IF NOT EXISTS `yshop_member_benefit_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `benefit_type` tinyint NOT NULL COMMENT '1折扣/2赠饮/3生日礼/4优先预订',
  `name` varchar(32) NOT NULL, `content` varchar(500) NOT NULL,
  `drink_product_id` bigint DEFAULT NULL,
  `birthday_gift_amount` decimal(10,2) DEFAULT NULL, `birthday_valid_days` int DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1, `sort` int NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), KEY `idx_member_benefit_type` (`benefit_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员权益配置';

CREATE TABLE IF NOT EXISTS `yshop_member_tag` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `tag` varchar(32) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`), UNIQUE KEY `uk_member_tag` (`member_id`, `tag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员标签';

-- ============================================================================
-- 4. 平板、门店运营、薪酬与小程序社交客户端
-- ============================================================================

CREATE TABLE IF NOT EXISTS `yshop_tablet_device` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_code` varchar(64) NOT NULL, `name` varchar(50) NOT NULL,
  `shop_id` bigint NOT NULL, `owner_id` bigint NOT NULL,
  `pairing_hash` char(64) DEFAULT NULL, `pairing_expires` datetime DEFAULT NULL,
  `token_hash` char(64) DEFAULT NULL, `token_expires` datetime DEFAULT NULL,
  `revoked` bit(1) NOT NULL DEFAULT b'1',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_tablet_device` (`device_code`),
  KEY `idx_tablet_token` (`token_hash`), KEY `idx_tablet_shop` (`shop_id`, `revoked`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平板只读设备';

CREATE TABLE IF NOT EXISTS `yshop_store_offline_payment_code` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `code_url` text NOT NULL COMMENT '收款码图片地址 JSON 数组（不限张数），兼容历史单张 URL',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_shop_id` (`shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店线下商户收款码';

CREATE TABLE IF NOT EXISTS `yshop_store_operation_setting` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL,
  `opening_time` varchar(5) NOT NULL DEFAULT '10:00',
  `closing_time` varchar(5) NOT NULL DEFAULT '22:00',
  `order_reminder_enabled` bit(1) NOT NULL DEFAULT b'1',
  `backup_reminder_enabled` bit(1) NOT NULL DEFAULT b'1',
  `currency_unit` varchar(10) NOT NULL DEFAULT 'CNY',
  `popup_notification_enabled` bit(1) NOT NULL DEFAULT b'1',
  `sms_notification_enabled` bit(1) NOT NULL DEFAULT b'0',
  `wechat_notification_enabled` bit(1) NOT NULL DEFAULT b'0',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_shop_id` (`shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店运营设置';

CREATE TABLE IF NOT EXISTS `yshop_operation_reminder` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `order_id` bigint NOT NULL,
  `reminder_key` varchar(80) NOT NULL, `type` varchar(32) NOT NULL,
  `title` varchar(64) NOT NULL, `content` varchar(255) NOT NULL,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0未读/1已读/2已处理/3已关闭',
  `trigger_time` datetime NOT NULL, `handler_id` bigint DEFAULT NULL,
  `handle_remark` varchar(200) DEFAULT NULL, `handle_time` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_reminder` ( `reminder_key`),
  KEY `idx_shop_status_time` (`shop_id`, `status`, `trigger_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店运营提醒';

CREATE TABLE IF NOT EXISTS `yshop_bartender_salary_stat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint DEFAULT NULL COMMENT '门店 ID', `maker_id` bigint NOT NULL COMMENT '主调用户 ID',
  `stat_date` date NOT NULL COMMENT '营业日', `cup_count` int NOT NULL DEFAULT 0 COMMENT '有效出杯数',
  `base_amount` decimal(10,2) NOT NULL DEFAULT 0.00, `tier_amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `total_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '当日应发',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_bartender_salary_day` (`shop_id`, `maker_id`, `stat_date`),
  KEY `idx_bartender_salary_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主调出杯薪酬日统计';

CREATE TABLE IF NOT EXISTS `system_social_client` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '应用名',
  `social_type` tinyint NOT NULL DEFAULT 0 COMMENT '社交平台类型',
  `user_type` tinyint NOT NULL DEFAULT 0 COMMENT '用户类型',
  `client_id` varchar(255) NOT NULL DEFAULT '' COMMENT '客户端编号',
  `client_secret` varchar(255) NOT NULL DEFAULT '' COMMENT '客户端密钥',
  `agent_id` varchar(255) DEFAULT '' COMMENT '代理编号',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0开启',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `creator` varchar(64) DEFAULT '', `updater` varchar(64) DEFAULT '',
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='社交客户端表';

-- ============================================================================
-- 5. 既有表字段和索引补齐。information_schema 判断保证重复执行安全。
-- ============================================================================

SET @schema_name := DATABASE();

-- yshop_store_order：堂食状态机。
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'dine_type') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `dine_type` tinyint NOT NULL DEFAULT 0 COMMENT ''订单类型：0非堂食/1堂食''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'table_id') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `table_id` bigint DEFAULT NULL COMMENT ''桌台 ID''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'table_code') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `table_code` varchar(20) DEFAULT NULL COMMENT ''桌号快照''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'order_state') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `order_state` tinyint DEFAULT NULL COMMENT ''堂食状态''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'server_id') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `server_id` bigint DEFAULT NULL COMMENT ''服务员 ID''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'table_session_id') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `table_session_id` bigint DEFAULT NULL COMMENT ''桌台会话快照''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'voucher_amount') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `voucher_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''验券抵扣金额''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'gift_amount') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `gift_amount` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''赠送权益抵扣金额''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'pay_offline_time') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `pay_offline_time` datetime DEFAULT NULL COMMENT ''线下到账确认时间''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'pay_offline_operator_id') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `pay_offline_operator_id` bigint DEFAULT NULL COMMENT ''线下到账确认人''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'payable_amount') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `payable_amount` decimal(10,2) DEFAULT NULL COMMENT ''确认到账时应收快照''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'online_pay_channel') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `online_pay_channel` varchar(32) DEFAULT NULL COMMENT ''堂食线上支付渠道快照''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'online_pay_session_hash') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `online_pay_session_hash` varchar(64) DEFAULT NULL COMMENT ''付款桌台凭证摘要，仅核对本单支付结果''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'state_version') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `state_version` int NOT NULL DEFAULT 0 COMMENT ''堂食状态乐观锁版本''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND column_name = 'is_timeout') = 0, 'ALTER TABLE `yshop_store_order` ADD COLUMN `is_timeout` tinyint NOT NULL DEFAULT 0 COMMENT ''是否超过出品时限''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = @schema_name AND table_name = 'yshop_store_order' AND index_name = 'idx_dine_state_timeout') = 0, 'ALTER TABLE `yshop_store_order` ADD KEY `idx_dine_state_timeout` (`dine_type`, `order_state`, `is_timeout`, `create_time`)', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order_status' AND column_name = 'operator_id') = 0, 'ALTER TABLE `yshop_store_order_status` ADD COLUMN `operator_id` bigint DEFAULT NULL COMMENT ''操作员工编号''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order_status' AND column_name = 'reason') = 0, 'ALTER TABLE `yshop_store_order_status` ADD COLUMN `reason` varchar(255) DEFAULT NULL COMMENT ''退单、赠饮、改价或抹零原因''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order_cart_info' AND column_name = 'maker_id') = 0, 'ALTER TABLE `yshop_store_order_cart_info` ADD COLUMN `maker_id` bigint DEFAULT NULL COMMENT ''出品确认人（主调）''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_order_cart_info' AND column_name = 'made_time') = 0, 'ALTER TABLE `yshop_store_order_cart_info` ADD COLUMN `made_time` datetime DEFAULT NULL COMMENT ''出品确认时间''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = @schema_name AND table_name = 'yshop_store_order_cart_info' AND index_name = 'idx_order_cart_maker_time') = 0, 'CREATE INDEX `idx_order_cart_maker_time` ON `yshop_store_order_cart_info` (`maker_id`, `made_time`)', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_store_product' AND column_name = 'ingredient_pics') = 0, 'ALTER TABLE `yshop_store_product` ADD COLUMN `ingredient_pics` varchar(3000) DEFAULT NULL COMMENT ''配料图片 JSON 数组''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_user' AND column_name = 'member_code') = 0, 'ALTER TABLE `yshop_user` ADD COLUMN `member_code` varchar(32) DEFAULT NULL COMMENT ''会员码''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_user' AND column_name = 'level_id') = 0, 'ALTER TABLE `yshop_user` ADD COLUMN `level_id` bigint DEFAULT NULL COMMENT ''会员等级''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @schema_name AND table_name = 'yshop_user' AND column_name = 'gift_remain') = 0, 'ALTER TABLE `yshop_user` ADD COLUMN `gift_remain` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''促销权益剩余额度''', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = @schema_name AND table_name = 'yshop_user' AND index_name = 'uk_user_member_code') = 0, 'CREATE UNIQUE INDEX `uk_user_member_code` ON `yshop_user` (`member_code`)', 'SELECT 1'); PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `yshop_user`
SET `member_code` = CONCAT('M', LPAD(`id`, 10, '0'))
WHERE `member_code` IS NULL OR `member_code` = '';

-- 会员优先预订：1仅桌台、2仅酒品/套餐、3桌台+酒品；联系方式仅用于可选联系。
CREATE TABLE IF NOT EXISTS `yshop_member_reservation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `shop_id` bigint NOT NULL,
  `reservation_type` tinyint NOT NULL COMMENT '1桌台 2酒品/套餐 3两者',
  `table_id` bigint DEFAULT NULL,
  `arrive_time` datetime NOT NULL,
  `party_size` int DEFAULT NULL,
  `product_items` json DEFAULT NULL COMMENT '预订酒品/套餐快照',
  `contact_mobile` varchar(32) DEFAULT NULL COMMENT '可选联系方式',
  `remark` varchar(200) DEFAULT NULL,
  `priority` tinyint NOT NULL DEFAULT 1 COMMENT '1会员优先 0普通',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0待确认 1已确认 2已到店 3已取消',
  `confirmed_by` bigint DEFAULT NULL,
  `confirmed_time` datetime DEFAULT NULL,
  `cancel_reason` varchar(200) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), KEY `idx_reservation_member` (`member_id`, `arrive_time`),
  KEY `idx_reservation_shop_status` (`shop_id`, `status`, `arrive_time`)
) COMMENT='会员桌台/酒品优先预订';

-- 执行完成后应返回 21：本项目新增的业务表数量（不含基座表）。
SELECT COUNT(*) AS old_tavern_new_table_count
FROM information_schema.tables
WHERE table_schema = @schema_name
  AND table_name IN (
    'yshop_table', 'yshop_table_session', 'yshop_table_business_session', 'yshop_table_operation', 'yshop_table_log',
    'yshop_dine_request', 'yshop_voucher_check', 'yshop_voucher_redeem_log', 'yshop_voucher_product', 'yshop_voucher_platform_config',
    'yshop_member_level', 'yshop_member_gift', 'yshop_member_benefit_log', 'yshop_member_benefit_config', 'yshop_member_tag',
    'yshop_tablet_device', 'yshop_store_operation_setting', 'yshop_operation_reminder', 'yshop_bartender_salary_stat', 'system_social_client',
    'yshop_member_reservation'
  );

-- 会员权益到期通知：渠道默认关闭，顾客主动订阅后才允许对客发送。
CREATE TABLE IF NOT EXISTS `yshop_member_expiry_subscription` (
  `id` bigint NOT NULL AUTO_INCREMENT, `member_id` bigint NOT NULL,
  `sms_enabled` bit(1) NOT NULL DEFAULT b'0',
  `wechat_ready` bit(1) NOT NULL DEFAULT b'0', `wechat_template_id` varchar(128) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_expiry_subscription_member` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员主动订阅到期提醒';

CREATE TABLE IF NOT EXISTS `yshop_member_expiry_notice` (
  `id` bigint NOT NULL AUTO_INCREMENT, `kind` varchar(16) NOT NULL,
  `benefit_id` bigint NOT NULL, `member_id` bigint NOT NULL, `expire_time` datetime NOT NULL,
  `reminder_days` tinyint NOT NULL, `channel` varchar(16) NOT NULL,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0处理中 1已提交渠道 2失败 3无可用授权',
  `channel_log_id` bigint DEFAULT NULL, `error_code` varchar(64) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_expiry_notice_once` (`kind`, `benefit_id`, `expire_time`, `reminder_days`, `channel`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='到期通知处理记录（不代表实际送达）';


-- 平板出品屏增强：新增表，不修改存量订单契约。部署前执行。
CREATE TABLE IF NOT EXISTS yshop_dine_production (
  id bigint NOT NULL AUTO_INCREMENT,
  order_id bigint NOT NULL,
  item_id bigint NOT NULL,
  product_id bigint NOT NULL,
  spec varchar(500) NOT NULL DEFAULT '',
  making int NOT NULL DEFAULT 0,
  ready int NOT NULL DEFAULT 0,
  creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (id), UNIQUE KEY uk_production_item (item_id),
  KEY idx_production_order (order_id),
  CONSTRAINT chk_production_counts CHECK (making >= 0 AND ready >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='堂食明细制作数量；历史进度由订单状态推导，不伪造操作人';

CREATE TABLE IF NOT EXISTS yshop_product_preparation (
  id bigint NOT NULL AUTO_INCREMENT,
  product_id bigint NOT NULL,
  steps text NOT NULL COMMENT '调制步骤文字，每行对应一张调制图',
  creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (id), UNIQUE KEY uk_preparation_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品调制步骤补充资料';

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2398, '明细制作操作', 'order:dine-order:production', 3, 8, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE permission=VALUES(permission), name=VALUES(name);
-- 由管理员按角色授权；不自动将制作权限授予兼职或财务。
