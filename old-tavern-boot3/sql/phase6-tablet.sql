-- 旧约酒馆改造 · 阶段 6：平板出品屏（只读设备凭证）
CREATE TABLE IF NOT EXISTS `yshop_tablet_device` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_code` varchar(64) NOT NULL,
  `name` varchar(50) NOT NULL,
  `shop_id` bigint NOT NULL,
  `owner_id` bigint NOT NULL,
  `pairing_hash` char(64) DEFAULT NULL,
  `pairing_expires` datetime DEFAULT NULL,
  `token_hash` char(64) DEFAULT NULL,
  `token_expires` datetime DEFAULT NULL,
  `revoked` bit(1) NOT NULL DEFAULT b'1',
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`), UNIQUE KEY `uk_tablet_device` (`device_code`),
  KEY `idx_tablet_token` (`token_hash`), KEY `idx_tablet_shop` (`shop_id`, `revoked`)
) COMMENT='平板只读设备';

INSERT INTO `system_menu` (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2378, '平板设备', '', 2, 4, 2330, 'tablet', 'ep:Monitor', 'mall/store/tablet/index', 'StoreTablet', 0, b'1', b'1', b'1', '1', '1', b'0'),
       (2379, '平板设备管理', 'store:tablet:manage', 3, 1, 2378, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort), parent_id = VALUES(parent_id), deleted = b'0', visible = b'1';
