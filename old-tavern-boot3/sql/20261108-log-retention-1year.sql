-- =============================================================================
-- 20261108 日志统一留存 1 年：注册日志清理定时任务
-- =============================================================================
-- 背景（2026-11-08 老板已确认）：全部日志统一保留 365 天。
-- 代码侧：infra 三个 CleanJob 常量由 14 天改为 365 天；新增
--   orderStatusLogCleanJob（订单操作日志 yshop_store_order_status）、
--   operateLogCleanJob（后台操作日志 system_operate_log）、
--   loginLogCleanJob（登录日志 system_login_log）三个清理 Job。
-- 本脚本：向 quartz 任务表 infra_job 注册 6 个清理任务（每日凌晨错峰执行）。
--
-- 执行顺序与前置条件：
--   1. 先部署包含对应 JobHandler 的后端版本（本脚本同批次的代码变更）；
--   2. 在目标库执行本脚本（仅本地开发库或经确认的测试库演练通过后，再上测试环境）。
-- 重复执行策略：幂等。按 handler_name 判断，已注册且未删除的任务不会重复插入。
-- 回退方案：如需停止清理，在后台「基础设施-定时任务」将对应任务状态改为停止，
--   或按 handler_name 执行 UPDATE infra_job SET status = 2 WHERE handler_name = '...';
--   注意：停止清理不会恢复已被物理删除的历史日志。
-- =============================================================================

-- 1. 访问日志清理（infra_api_access_log），每日 03:00
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '访问日志清理', 1, 'accessLogCleanJob', NULL, '0 0 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'accessLogCleanJob' AND `deleted` = 0);

-- 2. 错误日志清理（infra_api_error_log），每日 03:10
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '错误日志清理', 1, 'errorLogCleanJob', NULL, '0 10 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'errorLogCleanJob' AND `deleted` = 0);

-- 3. 定时任务日志清理（infra_job_log），每日 03:20
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '任务日志清理', 1, 'jobLogCleanJob', NULL, '0 20 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'jobLogCleanJob' AND `deleted` = 0);

-- 4. 订单操作日志清理（yshop_store_order_status），每日 03:30
-- 注意：该表承载订单状态流转与线下收款确认记录，留存 365 天为已确认的业务决定。
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '订单操作日志清理', 1, 'orderStatusLogCleanJob', NULL, '0 30 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'orderStatusLogCleanJob' AND `deleted` = 0);

-- 5. 后台操作日志清理（system_operate_log），每日 03:40
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '操作日志清理', 1, 'operateLogCleanJob', NULL, '0 40 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'operateLogCleanJob' AND `deleted` = 0);

-- 6. 登录日志清理（system_login_log），每日 03:50
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`,
                         `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '登录日志清理', 1, 'loginLogCleanJob', NULL, '0 50 3 * * ?', 0, 0, 0, '1', NOW(), '1', NOW(), 0x00
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'loginLogCleanJob' AND `deleted` = 0);

-- =============================================================================
-- 验证：执行后运行以下查询，应返回 6 行且 status 均为 1：
--   SELECT handler_name, status, cron_expression FROM infra_job
--   WHERE handler_name IN ('accessLogCleanJob','errorLogCleanJob','jobLogCleanJob',
--                          'orderStatusLogCleanJob','operateLogCleanJob','loginLogCleanJob')
--   ORDER BY handler_name;
-- =============================================================================
