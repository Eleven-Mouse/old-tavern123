-- 并桌释放原桌：扫码凭证绑定营业会话。执行前预检、备份，先在独立 MySQL 8 演练迁移和恢复。
-- DDL 隐式提交；先执行本脚本，再部署兼容版本。不得凭桌号批量回填历史会话。
SELECT DATABASE() AS target_database;
SELECT table_id, COUNT(*) AS active_sessions FROM yshop_table_business_session
 WHERE closed_time IS NULL AND deleted=0 GROUP BY table_id HAVING COUNT(*)>1;

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_table_merge_release$$
CREATE PROCEDURE migrate_table_merge_release()
BEGIN
 IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Select target database first'; END IF;
 IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
   AND table_name='yshop_table_session' AND column_name='business_session_id') THEN
  ALTER TABLE yshop_table_session ADD COLUMN business_session_id bigint DEFAULT NULL
   COMMENT '凭证绑定的营业会话，历史不可推断时为空';
 END IF;
END$$
CALL migrate_table_merge_release()$$
DROP PROCEDURE migrate_table_merge_release$$
DELIMITER ;

-- 后验：新版本签发的非空绑定必须存在；老凭证保持为空，关闭后不再提供猜测式历史读取。
SELECT a.id,a.table_id,a.business_session_id FROM yshop_table_session a
 LEFT JOIN yshop_table_business_session s ON s.id=a.business_session_id
 WHERE a.business_session_id IS NOT NULL AND s.id IS NULL;
-- 回退：关闭新并桌入口，保留新增列、已关闭会话和并桌历史，使用兼容版本处理。
-- 不重新打开源会话，不删除列，不以旧备份覆盖发布后的订单。
