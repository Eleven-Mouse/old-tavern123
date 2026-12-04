-- 整桌制作／出品请求记录；只新增表，不回填历史，不改订单、出品事件和工资。
-- 执行前：确认连接目标，备份数据库并保留校验结果；预检同名表是否存在及其结构。
-- SELECT DATABASE(), @@hostname, @@port;
-- SELECT TABLE_NAME FROM information_schema.TABLES
-- WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'yshop_dine_production_bulk_request';
-- 同名表已存在时先 SHOW CREATE TABLE 并逐项核对，不能用 IF NOT EXISTS 掩盖结构不一致。
-- 顺序：独立环境演练本脚本及恢复 → 受控迁移 → 兼容后端 → 平板新入口。
-- 重复执行不修改既有记录；回退先核实待确认请求、停用入口，保留本表及出品事实。
-- 禁止通过删表或恢复旧库覆盖发布后订单；订单及关联审计至少保留 3 年。

CREATE TABLE IF NOT EXISTS `yshop_dine_production_bulk_request` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '同一次点击重试必须沿用',
  `request_hash` char(64) NOT NULL COMMENT '请求路径、动作、会话及范围摘要',
  `operator_id` bigint NOT NULL COMMENT '服务端验证的实际点击员工',
  `shop_id` bigint NOT NULL,
  `table_id` bigint NOT NULL COMMENT '原请求桌台，主桌归属保存在范围快照',
  `business_session_id` bigint NOT NULL COMMENT '营业会话，不是扫码访问会话',
  `action` varchar(8) NOT NULL COMMENT 'START 或 READY',
  `quantity` int NOT NULL COMMENT '本次实际操作总份数，不等于计薪杯数',
  `scope_json` longtext NOT NULL COMMENT '持锁校验后的桌组、订单版本与明细数量快照',
  `result_json` longtext NOT NULL COMMENT '原成功结果，重放不得重新计算',
  `completed_time` datetime(6) NOT NULL,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_production_bulk_request` (`request_id`),
  KEY `idx_production_bulk_session` (`business_session_id`, `completed_time`),
  KEY `idx_production_bulk_operator` (`operator_id`, `completed_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='整桌制作幂等与审计，只随业务事务保存成功结果';
