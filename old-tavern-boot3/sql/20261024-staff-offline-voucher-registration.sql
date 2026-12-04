-- 仅交付，不在营业库执行。先完成单店迁移、备份及隔离库演练。
-- 预检：确认目标库、MySQL 8、InnoDB、原有堂食订单/幂等/券/提醒表均已部署。
SELECT DATABASE(), VERSION();
SELECT table_name, engine FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name IN
('yshop_store_order','yshop_dine_request','yshop_voucher_check','yshop_voucher_redeem_log','yshop_operation_reminder');

-- 独立请求表：不修改旧接口或历史订单；与创建订单的最终结果在同一事务提交。
CREATE TABLE IF NOT EXISTS yshop_staff_offline_request (
  request_id varchar(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  staff_id bigint NOT NULL,
  digest char(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  status varchar(16) CHARACTER SET ascii NOT NULL,
  order_no varchar(64) DEFAULT NULL,
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (request_id),
  KEY idx_staff_created (staff_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工补交请求，禁止定期删除以免丢失幂等结果';

CREATE TABLE IF NOT EXISTS yshop_voucher_registration_request (
  request_id varchar(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  operator_id bigint NOT NULL,
  digest char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  log_id bigint DEFAULT NULL,
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (request_id),
  KEY idx_registration_log (log_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='待核对登记幂等请求，不代表核销或抵扣';

CREATE TABLE IF NOT EXISTS yshop_voucher_registration_mutex (
  code_hash char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (code_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='券码登记并发锁，仅存摘要';

-- 重复执行：CREATE IF NOT EXISTS 保留记录；不代表可修正已存在的错误结构。
-- 执行后必须用 SHOW CREATE TABLE 对照本脚本验证列、主键、引擎和字符集。
-- 回退：先停用新端点/员工新客户端，回滚应用。保留上述表及全部幂等、订单、券日志。
-- 禁止回退时DROP/TRUNCATE；同一请求结果需长期保留，不能换编号重放。
