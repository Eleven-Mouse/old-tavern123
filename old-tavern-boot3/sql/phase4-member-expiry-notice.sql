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

INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '会员权益及优惠券到期通知', 1, 'memberExpiryNoticeJob', NULL, '0 0 * * * ?', 0, 0, 0, '1', '1'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'memberExpiryNoticeJob' AND deleted = b'0');

