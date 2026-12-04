-- phase5: 品牌更名数据订正（意向餐饮店 / yshop → 旧约酒馆）
-- 背景: 小程序点单页顶部标题、订单列表卡片店名均取自门店表及订单/商品/优惠券等快照字段，
--       种子数据中为旧品牌名「意向餐饮店」「yshop」，需数据订正后才会在端上显示为新品牌。
-- 幂等: 使用 REPLACE / 精确匹配，重复执行无副作用。
-- 适用库: drink-open（本地 127.0.0.1:3306）

-- 门店主表（点单页标题来源 store.name）
UPDATE `yshop_store_shop` SET `name` = REPLACE(`name`, '意向餐饮店', '旧约酒馆') WHERE `name` LIKE '%意向餐饮店%';
UPDATE `yshop_store_shop` SET `name` = '旧约酒馆' WHERE `name` = 'yshop';

-- 订单快照（订单列表卡片 shopName 来源）
UPDATE `yshop_store_order` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';
UPDATE `yshop_store_order` SET `shop_name` = '旧约酒馆' WHERE `shop_name` = 'yshop';

-- 商品 / 分类快照
UPDATE `yshop_store_product` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';
UPDATE `yshop_store_product_category` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';

-- 优惠券 / 券码 / 广告快照（逗号分隔店名，用 REPLACE 局部替换）
UPDATE `yshop_coupon` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';
UPDATE `yshop_coupon_user` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';
UPDATE `yshop_shop_ads` SET `shop_name` = REPLACE(`shop_name`, '意向餐饮店', '旧约酒馆') WHERE `shop_name` LIKE '%意向餐饮店%';
