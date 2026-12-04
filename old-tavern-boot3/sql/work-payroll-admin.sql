-- 管理员确认出勤工资；不回填历史，不默认启用新版，不自动授予管理权限。
CREATE TABLE IF NOT EXISTS `yshop_work_payroll_policy` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `effective_from` datetime NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_policy` (`shop_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_work_hourly_rate` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL, `effective_from` datetime NOT NULL, `hourly_rate` decimal(10,2) NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_rate` (`shop_id`,`employee_id`,`effective_from`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_work_attendance` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL,
  `start_time` datetime NOT NULL, `end_time` datetime NOT NULL, `hourly_rate` decimal(10,2) NOT NULL, `rate_id` bigint NOT NULL,
  `status` int NOT NULL DEFAULT 0 COMMENT '0待确认，1已确认', `version` int NOT NULL DEFAULT 0,
  `reason` varchar(500) NOT NULL, `confirmed_by` bigint DEFAULT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_work_attendance` (`shop_id`,`employee_id`,`start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `yshop_work_attendance_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `attendance_id` bigint NOT NULL, `operator_id` bigint NOT NULL, `action` varchar(32) NOT NULL,
  `reason` varchar(500) NOT NULL, `before_data` mediumtext, `after_data` mediumtext NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_work_audit` (`shop_id`,`attendance_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '出勤与时薪管理', 'salary:attendance:manage', 3, 10, parent.parent_id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'
FROM (SELECT MIN(parent_id) AS parent_id FROM system_menu WHERE permission='salary:report:query' AND deleted=b'0') parent
WHERE parent.parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='salary:attendance:manage' AND deleted=b'0');
