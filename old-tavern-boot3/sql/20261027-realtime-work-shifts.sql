-- 实时上下班。先完成work-payroll-admin.sql；备份出勤、时薪、工资及菜单相关数据，在独立环境演练后执行。
-- 可重复执行，不回填历史，不改原出勤表，不自动确认或发放工资，不增加角色权限。
-- 回退：先处理在岗班次并停止实时登记入口，再回退应用；保留本表和全部出勤/工资/审计数据，不DROP或整库恢复。
CREATE TABLE IF NOT EXISTS `yshop_work_shift` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shop_id` bigint NOT NULL, `employee_id` bigint NOT NULL,
  `start_time` datetime NOT NULL, `end_time` datetime DEFAULT NULL,
  `rate_id` bigint NOT NULL, `hourly_rate` decimal(10,2) NOT NULL,
  `started_by` bigint NOT NULL, `finished_by` bigint DEFAULT NULL,
  `start_request_id` varchar(64) NOT NULL, `attendance_id` bigint DEFAULT NULL,
  `active_slot` int DEFAULT 1 COMMENT '1在岗；结束后NULL，释放员工在岗唯一约束',
  `version` int NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '', `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '', `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_work_shift_request` (`start_request_id`),
  UNIQUE KEY `uk_work_shift_active` (`employee_id`,`active_slot`),
  UNIQUE KEY `uk_work_shift_attendance` (`attendance_id`),
  KEY `idx_work_shift_shop` (`shop_id`,`start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- 先迁移，再部署并重启后端以注册新Controller，最后更新后台资源；实际时间以服务端营业时区为准，部署须核对Asia/Shanghai。
