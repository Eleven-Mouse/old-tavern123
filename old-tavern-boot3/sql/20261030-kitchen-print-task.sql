-- 后厨打印任务预备迁移。执行前确认目标库、备份并完成恢复演练。
-- MySQL 8；可重复执行，但已有同名表时须人工核对结构，不会自动修复差异。
-- 此脚本只创建空表，不回填历史订单，也不触发打印。
SELECT DATABASE() AS target_database;
SELECT COUNT(*) AS existing_table FROM information_schema.tables
 WHERE table_schema = DATABASE() AND table_name = 'yshop_kitchen_print_task';

CREATE TABLE IF NOT EXISTS yshop_kitchen_print_task (
 id bigint NOT NULL AUTO_INCREMENT,
 order_id bigint NOT NULL,
 batch_id bigint NOT NULL,
 original_batch_id bigint DEFAULT NULL COMMENT '首次任务为批次ID，补打为NULL，唯一约束避免重复首次任务',
 original_task_id bigint DEFAULT NULL COMMENT '补打关联首次任务',
 request_id varchar(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT '补打幂等编号',
 reason varchar(200) DEFAULT NULL COMMENT '补打原因',
 snapshot longtext NOT NULL COMMENT '确认时后厨内容快照，不含会员和收款信息',
 state varchar(24) NOT NULL COMMENT 'PENDING、CLAIMED、SUBMITTED、UNKNOWN、CANCELLED',
 claim_token varchar(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
 claim_owner bigint DEFAULT NULL COMMENT '领取任务的打印账号',
 claimed_at datetime DEFAULT NULL,
 operator_id bigint DEFAULT NULL COMMENT '补打操作人',
 error_message varchar(500) DEFAULT NULL,
 create_time datetime NOT NULL,
 update_time datetime NOT NULL,
 PRIMARY KEY (id), UNIQUE KEY uk_kitchen_print_original (original_batch_id),
 UNIQUE KEY uk_kitchen_print_request (request_id),
 KEY idx_kitchen_print_state (state, id), KEY idx_kitchen_print_batch (batch_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后厨打印任务，打印系统提交不等于实际出纸';

-- 仅登记菜单与权限，不自动授予角色。请在测试环境按职责分配。
INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '后厨打印','order:kitchen-print:query',2,20,2175,'kitchen-print','ep:Printer','mall/order/kitchen-print/index','KitchenPrint',0,b'1',b'1',b'1','1','1',b'0'
WHERE EXISTS(SELECT 1 FROM system_menu WHERE id=2175 AND deleted=b'0')
AND NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:kitchen-print:query' AND deleted=b'0');
INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '后厨补打','order:kitchen-print:reprint',3,1,id,'','','',NULL,0,b'1',b'1',b'1','1','1',b'0'
FROM system_menu WHERE permission='order:kitchen-print:query' AND deleted=b'0'
AND NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:kitchen-print:reprint' AND deleted=b'0');
INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '打印终端','order:kitchen-print:worker',3,2,id,'','','',NULL,0,b'0',b'1',b'1','1','1',b'0'
FROM system_menu WHERE id=2175 AND deleted=b'0'
AND NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='order:kitchen-print:worker' AND deleted=b'0');

-- 后验：确认结构、索引及备份；任务记录不替代订单保存义务。
SHOW CREATE TABLE yshop_kitchen_print_task;
SELECT SUM(permission='order:kitchen-print:query') AS query_permission,
       SUM(permission='order:kitchen-print:reprint') AS reprint_permission,
       SUM(permission='order:kitchen-print:worker') AS worker_permission
FROM system_menu WHERE deleted=b'0';
-- 三项均须为1；不符时停止启用并核对菜单父节点及重复权限。
-- 回退：未启用时回退应用并保留空表；产生任务后保留任务和订单，禁止删除表回退。
