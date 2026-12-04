-- 权限管理菜单收敛：复用现有角色、账号和操作日志页面，不调整任何 REST 接口。
START TRANSACTION;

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

-- 继承旧审计目录或日志菜单的授权，避免菜单迁移后丢失操作审计访问权。
INSERT INTO system_role_menu (role_id, menu_id, creator, updater)
SELECT source.role_id, target.menu_id, source.creator, source.updater
FROM system_role_menu source
CROSS JOIN (SELECT 1 AS menu_id UNION ALL SELECT 500) target
WHERE source.menu_id IN (108, 500)
  AND source.deleted = b'0'
  AND NOT EXISTS (
    SELECT 1
    FROM system_role_menu existing
    WHERE existing.role_id = source.role_id
      AND existing.menu_id = target.menu_id

      AND existing.deleted = b'0'
  );

UPDATE system_menu
SET deleted = b'1', visible = b'0'
WHERE id = 108;

-- 权限管理仅保留三个直达入口及其按钮权限。
UPDATE system_menu
SET deleted = b'1', visible = b'0'
WHERE parent_id = 1 AND id NOT IN (100, 101, 500);

UPDATE system_menu child
INNER JOIN system_menu parent ON parent.id = child.parent_id
SET child.deleted = b'1', child.visible = b'0'
WHERE parent.parent_id = 1 AND parent.id NOT IN (100, 101, 500);

DELETE role_menu
FROM system_role_menu role_menu
INNER JOIN system_menu menu ON menu.id = role_menu.menu_id
LEFT JOIN system_menu parent ON parent.id = menu.parent_id
WHERE (menu.parent_id = 1 AND menu.id NOT IN (100, 101, 500))
   OR (parent.parent_id = 1 AND parent.id NOT IN (100, 101, 500));

COMMIT;

-- 验证：权限管理下应仅保留账号管理、角色管理、操作审计三个菜单。
SELECT id, name, path, component, sort
FROM system_menu
WHERE parent_id = 1 AND deleted = b'0'
ORDER BY sort, id;
