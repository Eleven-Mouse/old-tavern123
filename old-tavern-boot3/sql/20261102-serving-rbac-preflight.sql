-- 只读：先在独立测试库核对；已有角色的实际授权不由此脚本更改。
-- 核对服务员是否有接单/上桌权限、是否被直接或经其他角色授予出品权限。
SELECT r.code AS role_code, m.permission, COUNT(*) AS grants_count
FROM system_role r
JOIN system_role_menu rm ON rm.role_id=r.id AND rm.deleted=b'0'
JOIN system_menu m ON m.id=rm.menu_id AND m.deleted=b'0'
WHERE r.deleted=b'0' AND r.code IN ('tavern_waiter','tavern_head_bartender','tavern_part_time')
  AND m.permission IN ('order:dine-order:query','order:dine-order:query-all','order:dine-order:serve','order:dine-order:production','order:dine-order:settle')
GROUP BY r.code,m.permission ORDER BY r.code,m.permission;

-- 同一员工可有多个角色；需逐人核对是否通过其他角色获得出品或收款权限。
SELECT ur.user_id, r.code AS role_code, m.permission
FROM system_user_role ur
JOIN system_role r ON r.id=ur.role_id AND r.deleted=b'0'
JOIN system_role_menu rm ON rm.role_id=r.id AND rm.deleted=b'0'
JOIN system_menu m ON m.id=rm.menu_id AND m.deleted=b'0'
WHERE ur.deleted=b'0' AND m.permission IN ('order:dine-order:serve','order:dine-order:production','order:dine-order:settle')
ORDER BY ur.user_id,r.code,m.permission;
