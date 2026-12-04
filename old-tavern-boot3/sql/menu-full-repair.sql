-- 旧约酒馆后台菜单全量修复脚本
--
-- 适用：已由 yixiang-drink-open.sql（或 yixiang-drink-open-full.sql）初始化的库。
-- 范围：仅修复本项目改造涉及的 system_menu / system_role_menu；不删除业务数据，不裁剪未知菜单。
-- 执行前：先在测试库执行本脚本末尾的校验 SQL；生产库请先备份 system_menu、system_role_menu。
-- 执行后：所有管理端用户需退出并重新登录，才能重新拉取动态路由与权限。
--
-- 已修复的历史冲突：
-- 1. 2372 曾同时被“促销权益”和“经营数据导出”占用；导出按钮固定为 2380。
-- 2. 2351-2353 曾同时被验券按钮和桌台页面占用；固定为桌台页面。
--    验券按钮迁移至 2390-2395，避免再次串菜单类型与权限。

START TRANSACTION;

-- 一、固定一级菜单的层级和类型。2174/2175/2176/2330 是目录；2350 是独立业务页面。
UPDATE system_menu
SET name = '商品管理', type = 1, parent_id = 0, path = '/product', component = '', component_name = '',
    sort = 20, status = 0, visible = b'1', deleted = b'0'
WHERE id = 2174;

UPDATE system_menu
SET name = '桌台管理', type = 1, parent_id = 0, path = '/table', component = '', component_name = '',
    sort = 30, status = 0, visible = b'1', deleted = b'0'
WHERE id = 2330;

UPDATE system_menu
SET name = '订单管理', type = 1, parent_id = 0, path = '/order', component = '', component_name = '',
    sort = 40, status = 0, visible = b'1', deleted = b'0'
WHERE id = 2175;

UPDATE system_menu
SET name = '会员管理', type = 1, parent_id = 0, path = '/member', component = '', component_name = '',
    sort = 60, status = 0, visible = b'1', deleted = b'0'
WHERE id = 2176;

INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2350, '验券核销管理', '', 2, 70, 0, '/voucher', 'ep:Ticket', 'mall/voucher/index', 'Voucher', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 二、商品管理子页面。
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2360, '图片管理', '', 2, 4, 2174, 'image-management', 'ep:Picture', 'mall/product/imageManagement/index', 'ProductImageManagement', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2361, '成本记录', '', 2, 5, 2174, 'cost-record', 'ep:Coin', 'mall/product/costRecord/index', 'ProductCostRecord', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2362, '推荐标签', '', 2, 6, 2174, 'recommend-tag', 'ep:PriceTag', 'mall/product/recommendTag/index', 'ProductRecommendTag', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 三、桌台、平板与运营设置。2351-2353 专属于桌台子页面，不能再复用为验券按钮。
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2351, '桌台配置', 'store:table:query', 2, 1, 2330, 'config', 'ep:Setting', 'mall/store/table/config', 'StoreTableConfig', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2352, '桌台状态', 'store:table:query', 2, 2, 2330, 'status', 'ep:Grid', 'mall/store/table/status', 'StoreTableStatus', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2353, '二维码管理', 'store:table:qrcode', 2, 3, 2330, 'qrcode', 'ep:Grid', 'mall/store/table/qrcode', 'StoreTableQrcode', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2381, '运营设置', '', 2, 5, 2330, 'operation-setting', 'ep:Setting', 'mall/store/operation-setting/index', 'StoreOperationSetting', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2379, '平板设备管理', 'store:tablet:manage', 3, 1, 2378, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 平板设备已从桌台管理目录独立为一级菜单（sort 35，位于桌台管理与订单管理之间）。
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2378, '平板设备', '', 2, 35, 0, '/tablet', 'ep:Monitor', 'mall/store/tablet/index', 'StoreTablet', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

UPDATE system_menu
SET type = 3, parent_id = 2330, path = '', component = '', component_name = '', visible = b'1', deleted = b'0'
WHERE id IN (2331, 2332, 2333, 2334, 2335, 2336, 2337);

-- 四、订单管理：仅保留全部订单、订单详情、操作日志三个二级菜单。
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2340, '全部订单', '', 2, 1, 2175, 'dine-order', 'ep:Food', 'mall/order/dine-order/index', 'DineOrder', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2341, '堂食订单查询', 'order:dine-order:query', 3, 1, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2342, '堂食订单推进', 'order:dine-order:operate', 3, 2, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2343, '堂食订单结账', 'order:dine-order:settle', 3, 3, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2344, '堂食订单导出', 'order:dine-order:export', 3, 4, 2340, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2400, '订单详情', '', 2, 2, 2175, 'dine-order-detail', 'ep:Tickets', 'mall/order/dine-order/detail', 'DineOrderDetailMenu', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2345, '操作日志', '', 2, 3, 2175, 'dine-operation-log', 'ep:Document', 'mall/order/dine-order/log', 'DineOrderOperationLog', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2370, '经营分析', '', 1, 50, 0, '/analysis', 'ep:DataAnalysis', '', 'OrderAnalysisRoot', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2371, '经营数据', 'order:analysis:query', 2, 1, 2370, 'order-analysis', 'ep:TrendCharts', 'mall/order/analysis/index', 'OrderAnalysis', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2380, '经营数据导出', 'order:analysis:export', 3, 1, 2371, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 隐藏历史遗留页面，订单管理目录只展示以上三个菜单。
UPDATE system_menu SET visible = b'0' WHERE id IN (2207, 2307);

-- 五、会员管理。赠送金额是不可充值、不可提现的营销优惠额度，不是储值余额。
-- 旧的地址管理、用户账单管理不再作为会员管理目录项展示，保留软删记录便于回滚。
UPDATE system_role_menu
SET deleted = b'1'
WHERE deleted = b'0'
  AND menu_id IN (SELECT id FROM (SELECT id FROM system_menu WHERE id IN (2213, 2219) OR parent_id IN (2213, 2219)) AS old_member_menu);
UPDATE system_menu
SET deleted = b'1'
WHERE id IN (2213, 2219) OR parent_id IN (2213, 2219);

INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2183, '会员列表', '', 2, 1, 2176, 'user', 'ep:UserFilled', 'mall/member/user/index', 'User', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2375, '等级管理', '', 2, 2, 2176, 'level', 'ep:Medal', 'mall/member/level/index', 'MemberLevel', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2376, '会员等级查询', 'member:level:query', 3, 1, 2375, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2377, '会员等级保存', 'member:level:save', 3, 2, 2375, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2382, '标签管理', '', 2, 3, 2176, 'tag', 'ep:CollectionTag', 'mall/member/tag/index', 'MemberTag', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2410, '标签查询', 'member:tag:query', 3, 1, 2382, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2411, '标签保存', 'member:tag:set', 3, 2, 2382, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2372, '权益管理', '', 2, 4, 2176, 'benefit', 'ep:Present', 'mall/member/benefit/index', 'MemberBenefit', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2373, '权益查询', 'member:benefit:query', 3, 1, 2372, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2374, '权益保存', 'member:benefit:save', 3, 2, 2372, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2383, '赠送金额', '', 2, 5, 2176, 'gift', 'ep:Coin', 'mall/member/gift/index', 'MemberGift', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2412, '赠送金额查询', 'member:gift:query', 3, 1, 2383, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2413, '赠送金额登记', 'member:gift:create', 3, 2, 2383, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2384, '到期提醒', '', 2, 6, 2176, 'expire-reminder', 'ep:Bell', 'mall/member/expire-reminder/index', 'MemberExpireReminder', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2414, '到期提醒查询', 'member:gift:query', 3, 1, 2384, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2385, '消费记录', '', 2, 7, 2176, 'consume-record', 'ep:Document', 'mall/member/consume-record/index', 'MemberConsumeRecord', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2415, '消费记录查询', 'member:user-bill:query', 3, 1, 2385, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 六、验券按钮改用无冲突 ID。2351-2353 不再保留任何旧验券角色关联。
DELETE FROM system_role_menu WHERE menu_id IN (2351, 2352, 2353);

INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2390, '验券查询', 'voucher:query', 3, 1, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2391, '验券核销', 'voucher:check', 3, 2, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2392, '取消核销', 'voucher:cancel', 3, 3, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2393, '导入券码', 'voucher:import', 3, 4, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2394, '导出对账', 'voucher:export', 3, 5, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2395, '验券对账', 'voucher:reconcile', 3, 6, 2350, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

-- 旧验券菜单中未发生 ID 冲突的按钮，统一恢复为按钮类型和正确父级。
UPDATE system_menu
SET type = 3, parent_id = 2350, path = '', component = '', component_name = '', visible = b'1', deleted = b'0'
WHERE id IN (2354, 2355, 2356);

-- 七、菜单管理恢复展示。菜单管理（102）此前被隐藏并软删，现恢复为权限管理目录下的可见菜单。
-- 其按钮权限（1013-1016）同样被软删，需一并恢复，否则操作列的增删改按钮会被 v-hasPermi 隐藏。
UPDATE system_menu
SET visible = b'1', deleted = b'0'
WHERE id IN (102, 1013, 1014, 1015, 1016);

-- 八、按已有一级菜单授权给原角色。先复活历史软删关联，再补缺失关联，重复执行不产生新重复记录。
UPDATE system_role_menu target
JOIN (
  SELECT 1 AS source_menu_id, 102 AS menu_id
  UNION ALL SELECT 102, 1013 UNION ALL SELECT 102, 1014 UNION ALL SELECT 102, 1015 UNION ALL SELECT 102, 1016
  UNION ALL SELECT 2174 AS source_menu_id, 2002 AS menu_id UNION ALL SELECT 2174, 2162 UNION ALL SELECT 2174, 2168
  UNION ALL SELECT 2174, 2360 UNION ALL SELECT 2174, 2361 UNION ALL SELECT 2174, 2362
  UNION ALL SELECT 2330, 2331 UNION ALL SELECT 2330, 2332 UNION ALL SELECT 2330, 2333
  UNION ALL SELECT 2330, 2334 UNION ALL SELECT 2330, 2335 UNION ALL SELECT 2330, 2336 UNION ALL SELECT 2330, 2337
  UNION ALL SELECT 2330, 2351 UNION ALL SELECT 2330, 2352 UNION ALL SELECT 2330, 2353
  UNION ALL SELECT 2330, 2378 UNION ALL SELECT 2330, 2379 UNION ALL SELECT 2330, 2381
  UNION ALL SELECT 2175, 2340 UNION ALL SELECT 2175, 2341 UNION ALL SELECT 2175, 2342
  UNION ALL SELECT 2175, 2343 UNION ALL SELECT 2175, 2344 UNION ALL SELECT 2175, 2345
  UNION ALL SELECT 2175, 2400
  UNION ALL SELECT 2175, 2370 UNION ALL SELECT 2175, 2371 UNION ALL SELECT 2175, 2380
  UNION ALL SELECT 2176, 2183 UNION ALL SELECT 2176, 2372 UNION ALL SELECT 2176, 2373 UNION ALL SELECT 2176, 2374
  UNION ALL SELECT 2176, 2375 UNION ALL SELECT 2176, 2376 UNION ALL SELECT 2176, 2377
  UNION ALL SELECT 2176, 2382 UNION ALL SELECT 2176, 2383 UNION ALL SELECT 2176, 2384 UNION ALL SELECT 2176, 2385
  UNION ALL SELECT 2176, 2410 UNION ALL SELECT 2176, 2411 UNION ALL SELECT 2176, 2412 UNION ALL SELECT 2176, 2413
  UNION ALL SELECT 2176, 2414 UNION ALL SELECT 2176, 2415
  UNION ALL SELECT 2350, 2390 UNION ALL SELECT 2350, 2391 UNION ALL SELECT 2350, 2392
  UNION ALL SELECT 2350, 2393 UNION ALL SELECT 2350, 2394 UNION ALL SELECT 2350, 2395
) mapping ON mapping.menu_id = target.menu_id
JOIN system_role_menu source
  ON source.role_id = target.role_id
  AND source.menu_id = mapping.source_menu_id AND source.deleted = b'0'
SET target.deleted = b'0'
-- 显式限定目标菜单，兼容 Navicat / DataGrip 等客户端的安全更新检查。
WHERE target.deleted = b'1'
  AND target.menu_id IN (102, 1013, 1014, 1015, 1016, 2002, 2162, 2168, 2331, 2332, 2333, 2334, 2335, 2336, 2337,
                         2340, 2341, 2342, 2343, 2344, 2345, 2351, 2352, 2353,
                         2360, 2361, 2362, 2370, 2371, 2372, 2373, 2374, 2375,
                         2376, 2377, 2378, 2379, 2380, 2381, 2382, 2383, 2384, 2385,
                         2390, 2391, 2392, 2393, 2394, 2395, 2400, 2410, 2411, 2412,
                         2413, 2414, 2415);

INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT DISTINCT source.role_id, mapping.menu_id, source.creator, source.updater
FROM system_role_menu source
JOIN (
  SELECT 1 AS source_menu_id, 102 AS menu_id
  UNION ALL SELECT 102, 1013 UNION ALL SELECT 102, 1014 UNION ALL SELECT 102, 1015 UNION ALL SELECT 102, 1016
  UNION ALL SELECT 2174 AS source_menu_id, 2002 AS menu_id UNION ALL SELECT 2174, 2162 UNION ALL SELECT 2174, 2168
  UNION ALL SELECT 2174, 2360 UNION ALL SELECT 2174, 2361 UNION ALL SELECT 2174, 2362
  UNION ALL SELECT 2330, 2331 UNION ALL SELECT 2330, 2332 UNION ALL SELECT 2330, 2333
  UNION ALL SELECT 2330, 2334 UNION ALL SELECT 2330, 2335 UNION ALL SELECT 2330, 2336 UNION ALL SELECT 2330, 2337
  UNION ALL SELECT 2330, 2351 UNION ALL SELECT 2330, 2352 UNION ALL SELECT 2330, 2353
  UNION ALL SELECT 2330, 2378 UNION ALL SELECT 2330, 2379 UNION ALL SELECT 2330, 2381
  UNION ALL SELECT 2175, 2340 UNION ALL SELECT 2175, 2341 UNION ALL SELECT 2175, 2342
  UNION ALL SELECT 2175, 2343 UNION ALL SELECT 2175, 2344 UNION ALL SELECT 2175, 2345
  UNION ALL SELECT 2175, 2400
  UNION ALL SELECT 2175, 2370 UNION ALL SELECT 2175, 2371 UNION ALL SELECT 2175, 2380
  UNION ALL SELECT 2176, 2183 UNION ALL SELECT 2176, 2372 UNION ALL SELECT 2176, 2373 UNION ALL SELECT 2176, 2374
  UNION ALL SELECT 2176, 2375 UNION ALL SELECT 2176, 2376 UNION ALL SELECT 2176, 2377
  UNION ALL SELECT 2176, 2382 UNION ALL SELECT 2176, 2383 UNION ALL SELECT 2176, 2384 UNION ALL SELECT 2176, 2385
  UNION ALL SELECT 2176, 2410 UNION ALL SELECT 2176, 2411 UNION ALL SELECT 2176, 2412 UNION ALL SELECT 2176, 2413
  UNION ALL SELECT 2176, 2414 UNION ALL SELECT 2176, 2415
  UNION ALL SELECT 2350, 2390 UNION ALL SELECT 2350, 2391 UNION ALL SELECT 2350, 2392
  UNION ALL SELECT 2350, 2393 UNION ALL SELECT 2350, 2394 UNION ALL SELECT 2350, 2395
) mapping ON mapping.source_menu_id = source.menu_id
WHERE source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu existing
    WHERE existing.role_id = source.role_id AND existing.menu_id = mapping.menu_id
      AND existing.deleted = b'0'
  );

-- 会员菜单按需求图第二列对齐；标签入口保留在会员列表中，不删除标签数据或角色授权。
UPDATE system_menu SET name = '会员管理' WHERE id = 2176;
INSERT INTO system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2183, '会员列表', '', 2, 1, 2176, 'user', 'ep:UserFilled', 'mall/member/user/index', 'User', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2375, '等级管理', '', 2, 2, 2176, 'level', 'ep:Medal', 'mall/member/level/index', 'MemberLevel', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2372, '权益管理', '', 2, 3, 2176, 'benefit', 'ep:Present', 'mall/member/benefit/index', 'MemberBenefit', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2383, '赠送金额', '', 2, 4, 2176, 'gift', 'ep:Coin', 'mall/member/gift/index', 'MemberGift', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2384, '到期提醒', '', 2, 5, 2176, 'expire-reminder', 'ep:Bell', 'mall/member/expire-reminder/index', 'MemberExpireReminder', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2385, '消费记录', '', 2, 6, 2176, 'consume-record', 'ep:Document', 'mall/member/consume-record/index', 'MemberConsumeRecord', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon), component = VALUES(component),
  component_name = VALUES(component_name), status = VALUES(status), visible = b'1', deleted = b'0';

UPDATE system_menu SET visible = b'0'
WHERE parent_id = 2176 AND type IN (1, 2) AND id NOT IN (2183, 2375, 2372, 2383, 2384, 2385);
UPDATE system_menu SET parent_id = 2183
WHERE id IN (2410, 2411) AND type = 3;
-- 会员菜单对齐结束

COMMIT;

-- 校验 1：本项目路由菜单必须是 type=2，按钮必须是 type=3，且均未删除。
SELECT id, name, permission, type, parent_id, path, component, visible + 0 AS visible, deleted + 0 AS deleted
FROM system_menu
WHERE id IN (2340, 2341, 2342, 2343, 2344, 2345, 2350, 2351, 2352, 2353, 2370, 2371,
             2372, 2373, 2374, 2375, 2376, 2377, 2378, 2379, 2380, 2381, 2390, 2391,
             2392, 2393, 2394, 2395, 2400)
ORDER BY id;

-- 校验 2：正常应返回空；若有结果，说明仍有“按钮带页面路由”或“页面挂在按钮下”的脏数据。
SELECT m.id, m.name, m.type, m.parent_id, m.path, m.component
FROM system_menu m
WHERE m.deleted = b'0'
  AND (
    (m.type = 3 AND (m.path NOT IN ('', '#') OR m.component NOT IN ('', '#')))
    OR EXISTS (
      SELECT 1 FROM system_menu parent
      WHERE parent.id = m.parent_id AND parent.deleted = b'0' AND parent.type = 3 AND m.type <> 3
    )
  );

-- 校验 3：两个问题页面对应的动态路由记录必须存在。
SELECT id, name, type, parent_id, path, component
FROM system_menu
WHERE id IN (2176, 2330, 2372, 2378) AND deleted = b'0'
ORDER BY id;
