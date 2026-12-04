-- 点单主订单加锁查询：按桌台、堂食、未支付和进行中状态筛选并 FOR UPDATE。
-- 执行前先运行下列只读预检；确认不存在同名索引且 EXPLAIN 未命中等效索引后再执行 CREATE INDEX。
SHOW INDEX FROM yshop_store_order;
EXPLAIN SELECT id FROM yshop_store_order
WHERE table_id = 7 AND dine_type = 1 AND paid = 0 AND order_state BETWEEN 10 AND 60
FOR UPDATE;

CREATE INDEX idx_dine_table_active
  ON yshop_store_order (table_id, dine_type, paid, order_state, deleted);

SHOW INDEX FROM yshop_store_order WHERE Key_name = 'idx_dine_table_active';
