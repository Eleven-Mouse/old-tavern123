-- 前置：先执行会员经营及客户归属迁移；停写、备份并在独立 MySQL 演练。
-- 本表只记录启用后的事实，不推断或回填历史归属。重复执行不删除数据。
CREATE TABLE IF NOT EXISTS yshop_member_performance (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 operation_id BIGINT NOT NULL, source_operation_id BIGINT NOT NULL,
 member_id BIGINT NOT NULL, shop_id BIGINT NULL, employee_id BIGINT NULL, employee_name VARCHAR(100) NULL,
 amount DECIMAL(10,2) NOT NULL, business_date DATE NOT NULL, create_time DATETIME NOT NULL,
 UNIQUE KEY uk_member_performance_operation (operation_id),
 KEY idx_member_performance_employee_day (shop_id, employee_id, business_date),
 KEY idx_member_performance_source (source_operation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- 回退应用版本时保留本表和会员办理、退款流水，不得删除营业期间新增数据。
