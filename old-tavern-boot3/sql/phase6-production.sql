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

