-- 订正 yshop_table_business_session.table_code 过期快照。
-- 背景：换桌 transferSession 只迁移 table_id，不更新 table_code 快照，导致后续并桌标记
-- 显示旧桌号（如“已并入 C01”实际主桌为 A01）。代码修复后，存量未关闭会话仍需订正一次。
-- 执行要求：仅连接独立测试库并完成预检、备份后执行；不得连接真实营业库。
-- 可重复执行；只更新未关闭会话中桌号与桌台当前值不一致的行，不改动任何订单数据。
SELECT DATABASE() AS target_database;

-- 预检：列出将被订正的会话行，确认无输出或仅含预期行后再执行更新。
SELECT s.id, s.table_id, s.table_code AS session_table_code, t.table_code AS current_table_code,
       s.merged_into_id, s.closed_time
FROM yshop_table_business_session s
JOIN yshop_table t ON t.id = s.table_id
WHERE s.closed_time IS NULL AND BINARY s.table_code <> BINARY t.table_code;

-- 备份示例（执行前手动运行，表名按实际库调整）：
-- CREATE TABLE yshop_table_business_session_bak_20261111 AS
--   SELECT * FROM yshop_table_business_session WHERE closed_time IS NULL;

UPDATE yshop_table_business_session s
JOIN yshop_table t ON t.id = s.table_id
SET s.table_code = t.table_code
WHERE s.closed_time IS NULL AND BINARY s.table_code <> BINARY t.table_code;

-- 后验：订正后预检查询应无结果；并桌源桌会话的 merged_into_id 指向的主桌会话不得已关闭。
SELECT s.id, s.table_id, s.table_code
FROM yshop_table_business_session s
JOIN yshop_table t ON t.id = s.table_id
WHERE s.closed_time IS NULL AND BINARY s.table_code <> BINARY t.table_code;
SELECT s.id AS source_session_id, s.table_id AS source_table_id
FROM yshop_table_business_session s
LEFT JOIN yshop_table_business_session p ON p.id = s.merged_into_id
WHERE s.closed_time IS NULL AND s.merged_into_id IS NOT NULL
  AND (p.id IS NULL OR p.closed_time IS NOT NULL);

-- 回退：UPDATE yshop_table_business_session s JOIN yshop_table_business_session_bak_20261111 b
--         ON b.id = s.id SET s.table_code = b.table_code WHERE s.closed_time IS NULL;
-- 回退仅恢复桌号快照，不影响订单与账单；已关闭会话不参与订正，无需回退。
