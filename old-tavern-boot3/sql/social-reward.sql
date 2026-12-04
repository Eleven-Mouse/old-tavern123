-- 社媒活动、人工提交与审核奖励；仅新增表和权限，不自动授权、不执行付款。
CREATE TABLE IF NOT EXISTS `yshop_social_reward_activity` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `title` varchar(100) NOT NULL, `requirements` varchar(1000) NOT NULL,
  `reward_amount` decimal(8,2) NOT NULL, `start_date` date NOT NULL, `end_date` date NOT NULL,
  `enabled` bit(1) NOT NULL DEFAULT b'0', `version` int NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_social_activity_shop` (`shop_id`,`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_social_reward_evidence` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL, `file_url` varchar(2048) NOT NULL,
  `content_hash` varchar(64) NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_social_evidence_owner` (`shop_id`,`employee_id`,`content_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_social_reward_submission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `activity_id` bigint NOT NULL, `employee_id` bigint NOT NULL, `evidence_id` bigint NOT NULL,
  `content_hash` varchar(64) NOT NULL, `activity_title` varchar(100) NOT NULL, `requirements` varchar(1000) NOT NULL,
  `reward_amount` decimal(8,2) NOT NULL, `business_date` date NOT NULL, `note` varchar(500) DEFAULT NULL,
  `status` int NOT NULL DEFAULT 0, `reviewer_id` bigint DEFAULT NULL, `review_time` datetime DEFAULT NULL, `review_reason` varchar(500) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_social_submission_slot` (`activity_id`,`employee_id`,`business_date`,`status`),
  KEY `idx_social_submission_report` (`shop_id`,`business_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '员工社媒提交', 'social:reward:submit', 3, 13, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='social:reward:submit' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '社媒活动配置', 'social:reward:activity', 3, 13, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='social:reward:activity' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '社媒奖励查询', 'social:reward:query', 3, 13, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='social:reward:query' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '社媒人工审核', 'social:reward:review', 3, 13, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='social:reward:review' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '社媒奖励导出', 'social:reward:export', 3, 13, parent.id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM system_menu parent WHERE parent.component='mall/salary/server-commission/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='social:reward:export' AND deleted=b'0');
