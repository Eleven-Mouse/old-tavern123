-- 酒单分类对齐：保留已有分类编号、状态和商品归属，不创建“我的订单”分类。
-- 仅限 MySQL 8；已有库请先备份，确认下面的门店与租户编号，再单独执行。
SET @menu_shop_id := 2;
-- 上次中断后临时表仍可能存在；仅清理当前连接的本脚本临时表。
-- 若上次执行在事务中断，重跑前请先手动 ROLLBACK。
DROP TEMPORARY TABLE IF EXISTS tmp_tavern_menu_parent;
DROP TEMPORARY TABLE IF EXISTS tmp_tavern_menu_category;

CREATE TEMPORARY TABLE tmp_tavern_menu_category (
  parent_name varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
  name varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
  sort int NOT NULL,
  description varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL
);
INSERT INTO tmp_tavern_menu_category VALUES
('', '入门之约', 10, '第一次来的客人友好选择'),
('入门之约', '啤酒', 10, ''),
('入门之约', '清爽特调', 20, ''),
('入门之约', '无酒精', 30, ''),
('', '暗红之约', 20, '浪漫神秘风味'),
('暗红之约', '莓果特调', 10, ''),
('暗红之约', '玫瑰特调', 20, ''),
('暗红之约', '红酒基酒', 30, ''),
('', '黑金之约', 30, '深沉厚重风味'),
('黑金之约', '威士忌', 10, ''),
('黑金之约', '咖啡特调', 20, ''),
('黑金之约', '烟熏系列', 30, ''),
('', '失约之痛', 40, '情绪浓烈的夜晚'),
('失约之痛', '酸烈特调', 10, ''),
('失约之痛', '苦精系列', 20, ''),
('失约之痛', '高酒精度', 30, ''),
('', '复约之甜', 50, '收尾和庆祝'),
('复约之甜', '奶香特调', 10, ''),
('复约之甜', '果香特调', 20, ''),
('复约之甜', '甜酒', 30, ''),
('', '七罪特调', 60, '主调签名系列'),
('七罪特调', '暴食', 10, ''),
('七罪特调', '妒忌', 20, ''),
('七罪特调', '色欲', 30, ''),
('七罪特调', '傲慢', 40, ''),
('七罪特调', '愤怒', 50, ''),
('七罪特调', '懒惰', 60, ''),
('七罪特调', '贪婪', 70, ''),
('', '小吃配酒', 70, '搭配酒品的小食'),
('小吃配酒', '冷盘', 10, ''),
('小吃配酒', '热食', 20, ''),
('小吃配酒', '坚果', 30, ''),
('小吃配酒', '芝士', 40, '');

START TRANSACTION;
INSERT INTO yshop_store_product_category
  (shop_id, parent_id, shop_name, name, pic_url, sort, description, status, creator, updater, deleted)
SELECT s.id, 0, s.name, t.name, s.image, t.sort, t.description, 0, 'system', 'system', b'0'
FROM yshop_store_shop s CROSS JOIN tmp_tavern_menu_category t
WHERE s.id = @menu_shop_id AND s.deleted = b'0' AND t.parent_name = ''
  AND NOT EXISTS (SELECT 1 FROM yshop_store_product_category c
    WHERE c.shop_id = s.id AND COALESCE(c.parent_id, 0) = 0
      AND c.name = t.name AND c.deleted = b'0');

-- 分类表没有名称唯一索引；同一门店有重名一级分类时选最早编号，避免重复插入。
CREATE TEMPORARY TABLE tmp_tavern_menu_parent AS
SELECT MIN(id) AS id, name, shop_id
FROM yshop_store_product_category
WHERE shop_id = @menu_shop_id
  AND COALESCE(parent_id, 0) = 0 AND deleted = b'0'
GROUP BY name, shop_id;

INSERT INTO yshop_store_product_category
  (shop_id, parent_id, shop_name, name, pic_url, sort, description, status, creator, updater, deleted)
SELECT p.shop_id, p.id, s.name, t.name, s.image, t.sort, t.description, 0, 'system', 'system', b'0'
FROM tmp_tavern_menu_category t
JOIN tmp_tavern_menu_parent p ON p.name = t.parent_name
JOIN yshop_store_shop s ON s.id = p.shop_id AND s.deleted = b'0'
WHERE t.parent_name <> '' AND NOT EXISTS (
  SELECT 1 FROM yshop_store_product_category c
  WHERE c.shop_id = p.shop_id AND c.parent_id = p.id
    AND c.name = t.name AND c.deleted = b'0');

UPDATE yshop_store_product_category c
JOIN tmp_tavern_menu_parent p ON c.id = p.id
JOIN tmp_tavern_menu_category t ON t.parent_name = '' AND t.name = p.name
SET c.sort = t.sort, c.description = t.description, c.updater = 'system'
WHERE c.shop_id = @menu_shop_id AND c.deleted = b'0';
UPDATE yshop_store_product_category c
JOIN tmp_tavern_menu_parent p ON p.id = c.parent_id
JOIN tmp_tavern_menu_category t ON t.parent_name = p.name AND t.name = c.name
SET c.sort = t.sort, c.updater = 'system'
WHERE c.shop_id = @menu_shop_id AND c.deleted = b'0';
COMMIT;

-- 标准数据应返回 7 个一级分类、26 个二级分类；原有自定义分类不删除。
SELECT c.id, c.parent_id, c.name, c.sort, c.status
FROM yshop_store_product_category c
WHERE c.shop_id = @menu_shop_id AND c.deleted = b'0'
ORDER BY IF(c.parent_id = 0, c.id, c.parent_id), c.parent_id, c.sort;
DROP TEMPORARY TABLE tmp_tavern_menu_parent;
DROP TEMPORARY TABLE tmp_tavern_menu_category;
