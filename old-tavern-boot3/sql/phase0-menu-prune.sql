-- 旧约酒馆改造 · 阶段 0：后台管理端菜单裁剪
-- 适用对象：yixiang-drink-open 数据库。
-- 本脚本仅逻辑删除未保留的菜单及其角色关联，不删除业务数据或接口。

START TRANSACTION;

-- 合规下线：历史充值数据保留审计，但后台不得再暴露充值套餐及其操作权限。
UPDATE system_menu
SET deleted = b'1', visible = b'0'
WHERE id IN (2282, 2283, 2284, 2285, 2286, 2287);

DELETE FROM system_role_menu
WHERE menu_id IN (2282, 2283, 2284, 2285, 2286, 2287);

-- 保留菜单根节点，并将名称和层级调整为设计文档 2.4 的一级菜单。
UPDATE system_menu
SET name = '权限管理', parent_id = 0, path = '/permission', sort = 80
WHERE id = 1;

-- 权限管理：复用既有角色、用户和操作日志页面，统一为三个直达入口。
UPDATE system_menu
SET name = '账号管理', parent_id = 1, path = 'account', sort = 1,
    deleted = b'0', visible = b'1'
WHERE id = 100;

UPDATE system_menu
SET name = '角色管理', parent_id = 1, path = 'role', sort = 2,
    deleted = b'0', visible = b'1'
WHERE id = 101;

UPDATE system_menu
SET name = '操作审计', type = 2, parent_id = 1, path = 'operation-audit', icon = 'ep:Document',
    component = 'system/operatelog/index', component_name = 'SystemOperateLog', sort = 3,
    deleted = b'0', visible = b'1'
WHERE id = 500;

UPDATE system_menu
SET name = '系统设置', parent_id = 0, path = '/settings', sort = 90
WHERE id = 2;

UPDATE system_menu
SET name = '商品管理', parent_id = 0, path = '/product', sort = 20
WHERE id = 2174;

UPDATE system_menu
SET name = '桌台管理', parent_id = 0, path = '/table', sort = 30
WHERE id = 2330;

UPDATE system_menu
SET name = '订单管理', parent_id = 0, path = '/order', sort = 40
WHERE id = 2175;

UPDATE system_menu
SET name = '会员管理', parent_id = 0, path = '/member', sort = 60
WHERE id = 2176;

UPDATE system_menu
SET name = '验券核销管理', parent_id = 0, path = '/voucher', sort = 70
WHERE id = 2350;

-- 调整保留的二级菜单归属。
UPDATE system_menu
SET name = CASE id
  WHEN 2168 THEN '商品管理'
  WHEN 2002 THEN '分类管理'
  WHEN 2162 THEN '规格管理'
END,
sort = CASE id
  WHEN 2168 THEN 1
  WHEN 2002 THEN 2
  WHEN 2162 THEN 3
END,
parent_id = 2174,
deleted = b'0',
visible = b'1'
WHERE id IN (2002, 2162, 2168);

-- 补齐商品管理的二级菜单；页面先作为待接入入口保留，后续功能可独立演进。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2360, '图片管理', '', 2, 4, 2174, 'image-management', 'ep:picture', 'mall/product/imageManagement/index', 'ProductImageManagement', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2361, '成本记录', '', 2, 5, 2174, 'cost-record', 'ep:coin', 'mall/product/costRecord/index', 'ProductCostRecord', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2362, '推荐标签', '', 2, 6, 2174, 'recommend-tag', 'ep:price-tag', 'mall/product/recommendTag/index', 'ProductRecommendTag', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), type = VALUES(type), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name), sort = VALUES(sort),
  deleted = b'0', visible = b'1';

-- 将新菜单授予已具备“商品管理”权限的角色，保留原有租户归属。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT product_role.role_id, product_menu.menu_id, product_role.creator, product_role.updater
FROM system_role_menu product_role
CROSS JOIN (
  SELECT 2360 AS menu_id
  UNION ALL SELECT 2361
  UNION ALL SELECT 2362
) product_menu
WHERE product_role.menu_id = 2174
  AND product_role.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1
    FROM system_role_menu existing_menu
    WHERE existing_menu.role_id = product_role.role_id
      AND existing_menu.menu_id = product_menu.menu_id

      AND existing_menu.deleted = b'0'
  );
UPDATE system_menu SET parent_id = 2175 WHERE id IN (2207, 2340);

-- 保留一级、二级菜单以及二级菜单对应的按钮权限；其余菜单从导航和权限中下线。
-- 白名单基于固定 id 枚举，枚举不全时会误删整批菜单；按钮权限（type=3）
-- 一律跟随父菜单存活，父菜单保留则按钮保留，避免操作栏被清空。
-- 注意：后续 phase 脚本新增的菜单必须同步补进白名单，
-- 否则重跑本脚本会把它们当“未保留菜单”误删（2345/2370/2371/2375 曾被误删，见 phase8）。
CREATE TEMPORARY TABLE tmp_kept_menu AS
SELECT id FROM system_menu
WHERE id IN (
  1, 2, 100, 101, 500,
  2002, 2162, 2168, 2174, 2175, 2176, 2183, 2207,
  2360, 2361, 2362,
  2330, 2340, 2344, 2345, 2350,
  2370, 2371, 2372, 2375, 2378, 2381
)
OR parent_id IN (
  100, 101, 500,
  2002, 2162, 2168, 2183, 2207, 2330, 2340, 2344, 2345, 2350,
  2351, 2352, 2353, 2360, 2361, 2362,
  2371, 2372, 2375, 2378
);

UPDATE system_menu m
LEFT JOIN tmp_kept_menu kept ON kept.id = m.id
LEFT JOIN system_menu p ON p.id = m.parent_id AND p.deleted = b'0'
SET m.deleted = b'1', m.visible = b'0'
WHERE kept.id IS NULL
  AND NOT (m.type = 3 AND p.id IS NOT NULL);

DROP TEMPORARY TABLE tmp_kept_menu;

-- 删除已下线菜单的角色关联，避免遗留无效权限。
DELETE role_menu
FROM system_role_menu role_menu
INNER JOIN system_menu menu ON menu.id = role_menu.menu_id
WHERE menu.deleted = b'1';

COMMIT;

-- 验证：执行后应仅返回工作台以外的七个一级动态菜单。
SELECT id, name, path, sort
FROM system_menu
WHERE parent_id = 0 AND deleted = b'0'
ORDER BY sort, id;
