-- 旧约酒馆改造 · 阶段 4：会员权益（非储值）
-- 促销权益额度与 yshop_user.now_money 完全隔离，不得充值、提现、转赠或兑换现金。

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
) COMMENT='会员等级';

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
) COMMENT='会员促销权益额度（非储值）';

CREATE TABLE IF NOT EXISTS `yshop_member_benefit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `benefit_type` tinyint NOT NULL,
  `order_id` bigint DEFAULT NULL, `benefit_config_id` bigint DEFAULT NULL,
  `drink_redeem_order_id` bigint DEFAULT NULL, `value` varchar(64) DEFAULT NULL,
  `operator_id` bigint DEFAULT NULL, `remark` varchar(200) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`), KEY `idx_benefit_member` (`member_id`),
  UNIQUE KEY `uk_benefit_drink_order` (`drink_redeem_order_id`)
) COMMENT='会员权益流水';

CREATE TABLE IF NOT EXISTS `yshop_member_benefit_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `benefit_type` tinyint NOT NULL COMMENT '1折扣 2赠饮 3生日礼 4优先预订',
  `name` varchar(32) NOT NULL,
  `content` varchar(500) NOT NULL,
  `drink_product_id` bigint DEFAULT NULL,
  `birthday_gift_amount` decimal(10,2) DEFAULT NULL, `birthday_valid_days` int DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `sort` int NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), KEY `idx_member_benefit_type` (`benefit_type`)
) COMMENT='会员权益配置';

CREATE TABLE IF NOT EXISTS `yshop_member_tag` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL, `tag` varchar(32) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`), UNIQUE KEY `uk_member_tag` (`member_id`, `tag`)
) COMMENT='会员标签';

-- MySQL 不支持 ADD COLUMN IF NOT EXISTS 与 CREATE INDEX IF NOT EXISTS，
-- 通过 information_schema 生成幂等 ALTER，可重复执行。
SET @db_name := DATABASE();

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_user' AND column_name = 'member_code') = 0,
    'ALTER TABLE `yshop_user` ADD COLUMN `member_code` varchar(32) DEFAULT NULL COMMENT ''会员码''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_gift' AND column_name = 'benefit_config_id') = 0,
    'ALTER TABLE `yshop_member_gift` ADD COLUMN `benefit_config_id` bigint DEFAULT NULL, ADD COLUMN `grant_date` date DEFAULT NULL, ADD UNIQUE INDEX `uk_member_gift_auto` (`member_id`, `benefit_config_id`, `grant_date`)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_benefit_config' AND column_name = 'birthday_gift_amount') = 0,
    'ALTER TABLE `yshop_member_benefit_config` ADD COLUMN `birthday_gift_amount` decimal(10,2) DEFAULT NULL, ADD COLUMN `birthday_valid_days` int DEFAULT NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_benefit_config' AND column_name = 'drink_product_id') = 0,
    'ALTER TABLE `yshop_member_benefit_config` ADD COLUMN `drink_product_id` bigint DEFAULT NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_benefit_log' AND column_name = 'benefit_config_id') = 0,
    'ALTER TABLE `yshop_member_benefit_log` ADD COLUMN `benefit_config_id` bigint DEFAULT NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_benefit_log' AND column_name = 'drink_redeem_order_id') = 0,
    'ALTER TABLE `yshop_member_benefit_log` ADD COLUMN `drink_redeem_order_id` bigint DEFAULT NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = @db_name AND table_name = 'yshop_member_benefit_log' AND index_name = 'uk_benefit_drink_order') = 0,
    'ALTER TABLE `yshop_member_benefit_log` ADD UNIQUE INDEX `uk_benefit_drink_order` (`drink_redeem_order_id`)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_user' AND column_name = 'level_id') = 0,
    'ALTER TABLE `yshop_user` ADD COLUMN `level_id` bigint DEFAULT NULL COMMENT ''会员等级''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_user' AND column_name = 'gift_remain') = 0,
    'ALTER TABLE `yshop_user` ADD COLUMN `gift_remain` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''促销权益剩余额度''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = @db_name AND table_name = 'yshop_user' AND index_name = 'uk_user_member_code') = 0,
    'CREATE UNIQUE INDEX `uk_user_member_code` ON `yshop_user` (`member_code`)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 为存量会员补齐仅用于识别的会员码；历史 now_money 保留审计，但不再作为可用资金。
UPDATE `yshop_user`
SET `member_code` = CONCAT('M', LPAD(`id`, 10, '0'))
WHERE `member_code` IS NULL OR `member_code` = '';

-- 下线不在本次会员目录范围内的旧页面及其角色权限；保留记录以便审计和回滚。
UPDATE system_role_menu
SET deleted = b'1'
WHERE deleted = b'0'
  AND menu_id IN (SELECT id FROM (SELECT id FROM system_menu WHERE id IN (2213, 2219) OR parent_id IN (2213, 2219)) AS old_member_menu);
UPDATE system_menu
SET deleted = b'1'
WHERE id IN (2213, 2219) OR parent_id IN (2213, 2219);

INSERT INTO `system_menu` (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2183, '会员列表', '', 2, 1, 2176, 'user', 'ep:UserFilled', 'mall/member/user/index', 'User', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2372, '权益管理', '', 2, 4, 2176, 'benefit', 'ep:Present', 'mall/member/benefit/index', 'MemberBenefit', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2373, '权益查询', 'member:benefit:query', 3, 1, 2372, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2374, '权益保存', 'member:benefit:save', 3, 2, 2372, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2382, '标签管理', '', 2, 3, 2176, 'tag', 'ep:CollectionTag', 'mall/member/tag/index', 'MemberTag', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2383, '赠送金额', '', 2, 5, 2176, 'gift', 'ep:Coin', 'mall/member/gift/index', 'MemberGift', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2384, '到期提醒', '', 2, 6, 2176, 'expire-reminder', 'ep:Bell', 'mall/member/expire-reminder/index', 'MemberExpireReminder', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2385, '消费记录', '', 2, 7, 2176, 'consume-record', 'ep:Document', 'mall/member/consume-record/index', 'MemberConsumeRecord', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2410, '标签查询', 'member:tag:query', 3, 1, 2382, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2411, '标签保存', 'member:tag:set', 3, 2, 2382, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2412, '赠送金额查询', 'member:gift:query', 3, 1, 2383, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2413, '赠送金额登记', 'member:gift:create', 3, 2, 2383, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2414, '到期提醒查询', 'member:gift:query', 3, 1, 2384, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2415, '消费记录查询', 'member:user-bill:query', 3, 1, 2385, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
-- ON DUPLICATE KEY UPDATE 必须带上 type，否则与其它 phase 脚本 ID 冲突时残留旧 type，菜单会被错误显示为按钮。
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';

-- 初始化会员权益任务；按 handler_name 幂等插入，避免重复导入产生重复调度。
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '会员权益到期提醒', 1, 'memberGiftExpireJob', NULL, '0 0 9 * * ?', 0, 0, 0, '1', '1'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'memberGiftExpireJob' AND deleted = b'0');
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '会员等级重算', 1, 'memberLevelJob', NULL, '0 30 2 * * ?', 0, 0, 0, '1', '1'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'memberLevelJob' AND deleted = b'0');
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '会员生日礼发放', 1, 'memberBirthdayGiftJob', NULL, '0 5 0 * * ?', 0, 0, 0, '1', '1'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'memberBirthdayGiftJob' AND deleted = b'0');
-- upgrade_condition 填累计实付金额，例如 0、500、1500。

INSERT INTO `system_menu` (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2375, '等级管理', '', 2, 2, 2176, 'level', 'ep:Medal', 'mall/member/level/index', 'MemberLevel', 0, b'1', b'1', b'1', '1', '1', b'0'),
       (2376, '会员等级查询', 'member:level:query', 3, 1, 2375, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
       (2377, '会员等级保存', 'member:level:save', 3, 2, 2375, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';

-- 将已拥有“会员管理”目录权限的角色授权到新菜单和接口按钮；重复执行不产生重复数据。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT DISTINCT source.role_id, target.menu_id, source.creator, source.updater
FROM system_role_menu source
CROSS JOIN (
  SELECT 2183 AS menu_id UNION ALL SELECT 2372 UNION ALL SELECT 2373 UNION ALL SELECT 2374
  UNION ALL SELECT 2375 UNION ALL SELECT 2376 UNION ALL SELECT 2377 UNION ALL SELECT 2382
  UNION ALL SELECT 2383 UNION ALL SELECT 2384 UNION ALL SELECT 2385 UNION ALL SELECT 2410
  UNION ALL SELECT 2411 UNION ALL SELECT 2412 UNION ALL SELECT 2413 UNION ALL SELECT 2414
  UNION ALL SELECT 2415
) target
WHERE source.menu_id = 2176 AND source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu existing
    WHERE existing.role_id = source.role_id AND existing.menu_id = target.menu_id
      AND existing.deleted = b'0'
  );

-- 会员菜单按需求图第二列对齐；标签入口保留在会员列表中，不删除标签数据或角色授权。
UPDATE system_menu SET name = '会员管理' WHERE id = 2176;
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2183, '会员列表', '', 2, 1, 2176, 'user', 'ep:UserFilled', 'mall/member/user/index', 'User', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2375, '等级管理', '', 2, 2, 2176, 'level', 'ep:Medal', 'mall/member/level/index', 'MemberLevel', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2372, '权益管理', '', 2, 3, 2176, 'benefit', 'ep:Present', 'mall/member/benefit/index', 'MemberBenefit', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2383, '赠送金额', '', 2, 4, 2176, 'gift', 'ep:Coin', 'mall/member/gift/index', 'MemberGift', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2384, '到期提醒', '', 2, 5, 2176, 'expire-reminder', 'ep:Bell', 'mall/member/expire-reminder/index', 'MemberExpireReminder', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2385, '消费记录', '', 2, 6, 2176, 'consume-record', 'ep:Document', 'mall/member/consume-record/index', 'MemberConsumeRecord', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

UPDATE system_menu SET visible = b'0'
WHERE parent_id = 2176 AND type IN (1, 2) AND id NOT IN (2183, 2375, 2372, 2383, 2384, 2385);
UPDATE system_menu SET parent_id = 2183
WHERE id IN (2410, 2411) AND type = 3;
-- 会员菜单对齐结束
