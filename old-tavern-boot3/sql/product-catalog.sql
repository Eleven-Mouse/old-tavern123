-- 商品页面对齐：先执行本脚本，再部署包含 ingredientPics 字段的后端。
-- 适用于已完成阶段 0 初始化的数据库，可重复执行。
SET @catalog_db := DATABASE();
SET @catalog_sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema = @catalog_db AND table_name = 'yshop_store_product' AND column_name = 'ingredient_pics') = 0,
  'ALTER TABLE yshop_store_product ADD COLUMN ingredient_pics varchar(3000) DEFAULT NULL COMMENT ''配料图片 JSON 数组''',
  'SELECT 1');
PREPARE catalog_stmt FROM @catalog_sql;
EXECUTE catalog_stmt;
DEALLOCATE PREPARE catalog_stmt;

