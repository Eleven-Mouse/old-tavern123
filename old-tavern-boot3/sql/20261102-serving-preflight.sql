-- 逐杯上桌迁移前只读预检；先在已脱敏的独立测试库运行，禁止在营业库直接执行。
-- 本文件不修改数据，也不是迁移脚本。结果需结合订单日志逐笔核对，不能自动推导部分上桌数量。
-- 第一项用于确认依赖；缺表或缺列时不要继续运行下方查询。
SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'yshop_store_order_cart_info' AND column_name IN ('id', 'oid', 'batch_id', 'number', 'served_time'))
    OR (table_name = 'yshop_dine_order_batch' AND column_name IN ('id', 'order_id', 'state', 'served_time'))
    OR (table_name = 'yshop_dine_production' AND column_name IN ('item_id', 'order_id', 'making', 'ready', 'deleted')))
ORDER BY table_name, column_name;

-- 有上桌时间的有效明细仅作为人工核对线索；后续退单或换酒可能改变现有数量。
SELECT i.oid AS order_id, i.batch_id, i.id AS item_id, i.number, i.served_time,
       b.state AS batch_state, b.served_time AS batch_served_time,
       p.making, p.ready
FROM yshop_store_order_cart_info i
LEFT JOIN yshop_dine_order_batch b ON b.id = i.batch_id AND b.order_id = i.oid
LEFT JOIN yshop_dine_production p ON p.item_id = i.id AND p.deleted = b'0'
WHERE i.served_time IS NOT NULL
ORDER BY i.oid, i.batch_id, i.id;

-- 进行中批次没有逐杯历史记录，不能将未记录的上桌数量自动认定为零。
SELECT i.oid AS order_id, i.batch_id, i.id AS item_id, i.number, i.served_time,
       b.state AS batch_state, p.making, p.ready
FROM yshop_store_order_cart_info i
JOIN yshop_dine_order_batch b ON b.id = i.batch_id AND b.order_id = i.oid
LEFT JOIN yshop_dine_production p ON p.item_id = i.id AND p.deleted = b'0'
WHERE b.state IN (20, 30, 40) AND i.number > 0
ORDER BY i.oid, i.batch_id, i.id;

-- 检查当前有效明细与制作记录的归属、数量及批次上桌时间是否存在异常。
SELECT i.oid AS order_id, i.batch_id, i.id AS item_id, i.number, i.served_time,
       b.state AS batch_state, p.order_id AS production_order_id, p.making, p.ready
FROM yshop_store_order_cart_info i
LEFT JOIN yshop_dine_order_batch b ON b.id = i.batch_id AND b.order_id = i.oid
LEFT JOIN yshop_dine_production p ON p.item_id = i.id AND p.deleted = b'0'
WHERE i.batch_id IS NOT NULL AND i.number > 0
  AND (b.id IS NULL OR (p.item_id IS NOT NULL AND
       (p.order_id <> i.oid OR p.making < 0 OR p.ready < 0 OR p.making + p.ready > i.number))
       OR (b.state = 50 AND i.served_time IS NULL))
ORDER BY i.oid, i.batch_id, i.id;
