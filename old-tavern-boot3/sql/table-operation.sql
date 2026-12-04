-- 桌台操作增强：执行前确认当前数据库已经执行 yixiang-drink-open-full.sql 中的阶段1、阶段2脚本。
-- 本脚本可重复安全地执行一次；生产执行前请先备份并在测试库验证。

CREATE TABLE IF NOT EXISTS `yshop_table_business_session` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '营业会话id',
  `table_id` bigint NOT NULL COMMENT '当前桌台id',
  `shop_id` bigint NOT NULL COMMENT '门店id',
  `table_code` varchar(20) NOT NULL COMMENT '开台桌号快照',
  `primary_order_id` bigint DEFAULT NULL COMMENT '当前主订单',
  `merged_into_id` bigint DEFAULT NULL COMMENT '并入的目标营业会话',
  `opened_time` datetime NOT NULL COMMENT '营业开始时间',
  `closed_time` datetime DEFAULT NULL COMMENT '营业结束时间',
  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_table_open` (`table_id`, `closed_time`),
  KEY `idx_shop_open` (`shop_id`, `closed_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台营业会话';

CREATE TABLE IF NOT EXISTS `yshop_table_operation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '操作id',
  `request_id` varchar(64) NOT NULL COMMENT '幂等请求号',
  `operator_id` bigint NOT NULL COMMENT '操作人',
  `request_data` json NOT NULL COMMENT '原始请求',
  `action` varchar(16) NOT NULL COMMENT 'CHANGE/MERGE/SPLIT',
  `source_table_id` bigint NOT NULL COMMENT '源桌台',
  `target_table_id` bigint NOT NULL COMMENT '目标桌台',
  `reason` varchar(200) NOT NULL COMMENT '原因',
  `before_data` json NOT NULL COMMENT '操作前快照',
  `after_data` json NOT NULL COMMENT '操作后快照',
  `result_order_id` bigint DEFAULT NULL COMMENT '结果订单',
  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  KEY `idx_source_target` (`source_table_id`, `target_table_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='桌台换并分操作审计';

-- 将桌台管理改为目录，并增加三个职责清晰的页面。菜单类型取值沿用 system_menu 约定：1目录/2菜单/3按钮。
UPDATE `system_menu` SET `type` = 1, `component` = '', `component_name` = '', `path` = '/table'
WHERE `id` = 2330;

INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES
(2351, '桌台配置', 'store:table:query', 2, 1, 2330, 'config', 'ep:setting', '/mall/store/table/config', 'StoreTableConfig', 0, b'1', b'1', b'1', '', NOW(), '', NOW(), b'0'),
(2352, '桌台状态', 'store:table:query', 2, 2, 2330, 'status', 'ep:grid', '/mall/store/table/status', 'StoreTableStatus', 0, b'1', b'1', b'1', '', NOW(), '', NOW(), b'0'),
(2353, '二维码管理', 'store:table:qrcode', 2, 3, 2330, 'qrcode', 'ep:Grid', '/mall/store/table/qrcode', 'StoreTableQrcode', 0, b'1', b'1', b'1', '', NOW(), '', NOW(), b'0')
-- 注意：2351-2353 在全量脚本中已被“验券”按钮占用（type=3），ID 冲突时必须连 type 一起覆盖，
-- 否则残留 type=3 会被路由接口当作按钮过滤，导致 /table 目录无子路由而白屏。
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `permission` = VALUES(`permission`), `type` = VALUES(`type`), `component` = VALUES(`component`), `component_name` = VALUES(`component_name`), `path` = VALUES(`path`), `parent_id` = VALUES(`parent_id`), `deleted` = b'0';
