-- 堂食顾客提交幂等：同一 request_id 只会创建或追加一次订单。
CREATE TABLE IF NOT EXISTS `yshop_dine_request` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL COMMENT '客户端幂等键',
  `table_id` bigint NOT NULL COMMENT '提交时桌台',
  `operation` varchar(16) NOT NULL COMMENT '操作类型，当前为 SUBMIT',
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

-- request_id 记录建议保留至少 7 天；清理任务上线前不得删除未满 7 天的数据。
