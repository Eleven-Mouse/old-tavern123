-- 线下商户收款码支持多张图片（不限制张数）：code_url 改存 JSON 数组字符串（如 ["url1","url2"]），
-- 兼容历史单张裸 URL（展示端按“先试 JSON 数组、失败按单 URL”解析）。
--
-- 前置条件：已存在 yshop_store_offline_payment_code 表（见 phase10-offline-payment-code.sql）。
-- 执行顺序：部署本版本后端之前执行；仅此一条 DDL，无数据改写，历史单张 URL 原样保留。
-- 重复执行：MODIFY 为幂等 DDL，可重复执行。
-- 回退：TEXT 列无默认值，回退到 varchar(1024) 前必须确认 MAX(LENGTH(code_url)) <= 1024，否则会截断数据：
--   ALTER TABLE `yshop_store_offline_payment_code` MODIFY COLUMN `code_url` varchar(1024) NOT NULL DEFAULT '';
ALTER TABLE `yshop_store_offline_payment_code`
  MODIFY COLUMN `code_url` text NOT NULL COMMENT '收款码图片地址 JSON 数组（不限张数），兼容历史单张 URL';
