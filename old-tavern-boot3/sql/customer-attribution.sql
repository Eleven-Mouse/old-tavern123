-- 首次新客归属与原始下单营业日快照；不回填旧客户，不更换已有归属。
CREATE TABLE IF NOT EXISTS `yshop_customer_invitation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL, `token_hash` char(64) NOT NULL,
  `expires_at` datetime(6) NOT NULL, `used_by` bigint DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_invitation_hash` (`token_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_customer_attribution` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL, `member_id` bigint NOT NULL, `invitation_id` bigint NOT NULL,
  `bound_time` datetime(6) NOT NULL, `business_date` date NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customer_owner` (`member_id`),
  KEY `idx_owner_shop_day` (`shop_id`,`business_date`,`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_customer_order_attribution` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL, `attribution_id` bigint NOT NULL, `member_id` bigint NOT NULL, `employee_id` bigint NOT NULL,
  `business_date` date NOT NULL COMMENT '原始下单营业日，分桌继承，不因操作跨06而变复购',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customer_order` (`order_id`),
  KEY `idx_customer_order_day` (`business_date`,`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '新客引导绑定', 'customer:attribution:invite', 3, 12, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='customer:attribution:invite' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '归属与个人复购查询', 'customer:attribution:query', 3, 12, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='customer:attribution:query' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '归属与个人复购导出', 'customer:attribution:export', 3, 12, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='customer:attribution:export' AND deleted=b'0');
