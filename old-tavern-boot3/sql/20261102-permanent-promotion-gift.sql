-- 永久促销权益基础迁移；本脚本不发放抽奖权益，不修改历史订单或额度。
-- 先在独立环境预检三表结构、行数和权益汇总，完整备份并验证可恢复；停写后执行。
-- 若列已允许 NULL，可安全重复执行。先执行本脚本，再部署支持 NULL 的应用；禁止旧版应用消费永久权益。
-- 回退前停止写入并确认不存在 expire_time IS NULL 的权益及使用流水；若已产生，保留数据并先制定补偿方案，不能直接改回 NOT NULL。
-- 恢复演练使用备份副本；不得覆盖发布后新增的订单、收款或权益流水。
SELECT TABLE_NAME, COLUMN_NAME, IS_NULLABLE, COLUMN_TYPE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND COLUMN_NAME = 'expire_time'
  AND TABLE_NAME IN ('yshop_member_gift', 'yshop_member_gift_usage', 'yshop_member_batch_gift_usage');
ALTER TABLE yshop_member_gift MODIFY COLUMN expire_time datetime NULL DEFAULT NULL;
ALTER TABLE yshop_member_gift_usage MODIFY COLUMN expire_time datetime NULL DEFAULT NULL;
ALTER TABLE yshop_member_batch_gift_usage MODIFY COLUMN expire_time datetime NULL DEFAULT NULL;
