-- 会员优先预订：1仅桌台、2仅酒品/套餐、3桌台+酒品。
-- 联系方式为可选字段，不能作为预订或点单的前置条件。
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

SET @db_name := DATABASE();
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = @db_name AND table_name = 'yshop_member_reservation' AND column_name = 'priority') = 0,
    'ALTER TABLE `yshop_member_reservation` ADD COLUMN `priority` tinyint NOT NULL DEFAULT 1 COMMENT ''1会员优先 0普通''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 后台入口与接口权限，挂在“桌台管理”目录下。
INSERT INTO `system_menu` (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2430, '预约订座', '', 2, 6, 2330, 'reservation', 'ep:Calendar', 'mall/store/reservation/index', 'StoreReservation', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2431, '预约订座查询', 'store:reservation:query', 3, 1, 2430, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2432, '预约订座处理', 'store:reservation:operate', 3, 2, 2430, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component), component_name = VALUES(component_name), deleted = b'0', visible = b'1';

INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT DISTINCT source.role_id, target.menu_id, source.creator, source.updater
FROM system_role_menu source
CROSS JOIN (SELECT 2430 AS menu_id UNION ALL SELECT 2431 UNION ALL SELECT 2432) target
WHERE source.menu_id = 2330 AND source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu existing
    WHERE existing.role_id = source.role_id AND existing.menu_id = target.menu_id
      AND existing.deleted = b'0'
  );
