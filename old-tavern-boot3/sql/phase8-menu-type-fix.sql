-- 旧约酒馆改造 · 阶段 8：菜单类型数据修复
-- 背景：phase4-member-benefit.sql 与 phase5-order-analysis.sql 曾同时使用菜单 ID 2372，
-- 且 ON DUPLICATE KEY UPDATE 未覆盖 type 字段，后执行方只改名不改类型，
-- 导致“促销权益”(应为菜单 type=2) 与“经营数据导出”(应为按钮 type=3) 之一在库中类型错误。
-- 本脚本幂等，可重复执行；修复后推荐依次重跑 phase4、phase5 校验。
-- 菜单类型约定：1 目录 / 2 菜单 / 3 按钮。

START TRANSACTION;

-- 1) 若 2372 当前被“经营数据导出”按钮占用（先执行了 phase5 的库），将其连同角色关联迁出到 2380。
UPDATE system_role_menu rm
JOIN system_menu m ON m.id = rm.menu_id
SET rm.menu_id = 2380
WHERE rm.menu_id = 2372 AND m.permission = 'order:analysis:export';

UPDATE system_menu
SET id = 2380
WHERE id = 2372 AND permission = 'order:analysis:export';

-- 2) 重申 2372 = 促销权益菜单（type=2），完整覆盖被污染的行（含 parent_id、component）。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2372, '促销权益', '', 2, 2, 2176, 'gift', 'ep:Present', 'mall/member/gift/index', 'MemberGift', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  deleted = b'0', visible = b'1';

-- 3) 重申 2380 = 经营数据导出按钮（type=3）。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (2380, '经营数据导出', 'order:analysis:export', 3, 1, 2371, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  deleted = b'0', visible = b'1';

COMMIT;

-- ============================================================
-- 第二部分：菜单误删/误隐藏修复（2026-10 桌台联调期排查结论）
-- 背景：phase0-menu-prune.sql 的白名单枚举于其编写时点，未覆盖后续
-- phase2/4/5 新增菜单；重跑裁剪后 2345/2370/2371/2375 被逻辑删除
-- （prune 同步清了 visible 与角色关联，按钮子级因“跟随父行存活”条款幸存）；
-- 2351-2353 被隐藏（visible=0）；2378/2379 平板菜单未入库；运营设置菜单缺失。
-- 本段幂等，可重复执行。phase0-menu-prune.sql 白名单已同步修正。
-- ============================================================

START TRANSACTION;

-- 1) 复活被裁剪误删的目录/菜单（prune 的删除签名是 deleted=1 且 visible=0，一并恢复）。
UPDATE system_menu
SET deleted = b'0', visible = b'1'
WHERE id IN (2345, 2370, 2371, 2375);

-- 2) 恢复被隐藏的桌台子页面。
UPDATE system_menu
SET visible = b'1'
WHERE id IN (2351, 2352, 2353) AND deleted = b'0';

-- 2.1) 重申被手工改错类型的行（2026-10 联调期发现）：验券核销管理/平板设备应为菜单，导入券码应为按钮。
UPDATE system_menu SET type = 2 WHERE id = 2350 AND deleted = b'0';
UPDATE system_menu SET type = 3, path = '' WHERE id = 2354 AND deleted = b'0';

-- 3) 补齐缺失菜单：平板设备（phase6 数据补入库）、运营设置（挂桌台管理目录下，权限复用 store:shop:update）。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES
  (2378, '平板设备', '', 2, 4, 2330, 'tablet', 'ep:Monitor', 'mall/store/tablet/index', 'StoreTablet', 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2379, '平板设备管理', 'store:tablet:manage', 3, 1, 2378, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0'),
  (2381, '运营设置', '', 2, 5, 2330, 'operation-setting', 'ep:Setting', 'mall/store/operation-setting/index', 'StoreOperationSetting', 0, b'1', b'1', b'1', '1', '1', b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), permission = VALUES(permission), type = VALUES(type), sort = VALUES(sort),
  parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  deleted = b'0', visible = b'1';

-- 4) 补角色授权：prune 曾物理删除被删菜单的角色关联；按各 phase 既有授权口径补回。
-- 口径：堂食订单(2341)→操作日志；订单管理(2175)→经营分析整套；会员管理(2176)→会员等级；桌台管理(2330)→桌台子页面/平板/运营设置。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT DISTINCT src.role_id, target.menu_id, src.creator, src.updater
FROM system_role_menu src
CROSS JOIN (
  SELECT 2345 AS menu_id, 2341 AS via_menu UNION ALL
  SELECT 2370, 2175 UNION ALL SELECT 2371, 2175 UNION ALL SELECT 2380, 2175 UNION ALL
  SELECT 2375, 2176 UNION ALL
  SELECT 2351, 2330 UNION ALL SELECT 2352, 2330 UNION ALL SELECT 2353, 2330 UNION ALL
  SELECT 2378, 2330 UNION ALL SELECT 2379, 2330 UNION ALL SELECT 2381, 2330
) target
WHERE src.menu_id = target.via_menu AND src.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM system_role_menu exist_menu
    WHERE exist_menu.role_id = src.role_id AND exist_menu.menu_id = target.menu_id
      AND exist_menu.deleted = b'0'
  );

COMMIT;

-- 验证 1：两条菜单的类型应分别为 2 和 3。
SELECT id, name, permission, type, parent_id, path, component
FROM system_menu
WHERE id IN (2372, 2380) AND deleted = b'0';

-- 验证 2：排查其余同类污染——带路由信息却标成按钮、或父级是按钮的行；正常应返回空。
-- 说明：path/component 为 '#' 是老数据对按钮的占位写法，不算污染，予以排除。
SELECT id, name, permission, type, parent_id, path, component
FROM system_menu m
WHERE m.deleted = b'0'
  AND (
    (m.type = 3 AND (m.path NOT IN ('', '#') OR m.component NOT IN ('', '#')))
    OR EXISTS (SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = b'0' AND p.type = 3 AND m.type <> 3)
  );

-- 验证 3：本部分涉及的行应全部为 visible=1、deleted=0（2379 为按钮也应为 deleted=0）。
SELECT id, name, type, parent_id, visible + 0 AS vis, deleted + 0 AS del
FROM system_menu
WHERE id IN (2345, 2370, 2371, 2375, 2351, 2352, 2353, 2378, 2379, 2381)
ORDER BY id;
