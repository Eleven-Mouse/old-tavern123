-- 服务员权限只读诊断（MySQL 8），在出问题的环境执行。
-- 将下方空字符串替换为服务员登录账号；不要填写密码。
-- 仅查询，不修改账号、角色、权限或业务数据。
SET @staff_login = CONVERT('' USING utf8mb4) COLLATE utf8mb4_unicode_ci;

-- 1. 确认环境及账号状态：status=0 为启用；无结果表示账号未找到或已删除。
SELECT DATABASE() AS current_database, @@hostname AS database_host;
SELECT id AS user_id, username, status AS user_status
FROM system_users
WHERE username = @staff_login AND deleted = b'0';

-- 2. 确认账号实际关联的角色；角色名称不会自动产生权限。
SELECT u.id AS user_id, r.id AS role_id, r.name AS role_name,
       r.code AS role_code, r.status AS role_status
FROM system_users u
LEFT JOIN system_user_role ur ON ur.user_id = u.id AND ur.deleted = b'0'
LEFT JOIN system_role r ON r.id = ur.role_id AND r.deleted = b'0'
WHERE u.username = @staff_login AND u.deleted = b'0'
ORDER BY r.id;

-- 3. 按当前后端的角色权限判定方式检查三项基础权限。
-- 超级管理员按后端既有规则拥有全部权限；普通角色必须关联对应菜单。
-- 菜单已停用另行告警：不能以页面上的勾选状态代替数据库检查。
WITH required_permissions AS (
    SELECT 'order:dine-order:query' AS permission, '工作台及订单查询' AS capability
    UNION ALL SELECT 'order:dine-order:create', '代客下单'
    UNION ALL SELECT 'order:dine-order:add-items', '加单'
), enabled_roles AS (
    SELECT DISTINCT r.id, r.code
    FROM system_users u
    JOIN system_user_role ur ON ur.user_id = u.id AND ur.deleted = b'0'
    JOIN system_role r ON r.id = ur.role_id AND r.deleted = b'0' AND r.status = 0
    WHERE u.username = @staff_login AND u.deleted = b'0' AND u.status = 0
)
SELECT p.capability, p.permission,
       CASE
           WHEN EXISTS (SELECT 1 FROM enabled_roles WHERE code = 'super_admin')
               THEN '已授权（超级管理员）'
           WHEN EXISTS (
               SELECT 1 FROM enabled_roles r
               JOIN system_role_menu rm ON rm.role_id = r.id AND rm.deleted = b'0'
               JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
               WHERE m.permission = p.permission
           ) THEN '已关联权限'
           ELSE '缺少权限或账号/角色未启用'
       END AS authorization_result
FROM required_permissions p;

-- 4. 显示三项权限的菜单登记与本账号授权关系，区分菜单缺失和角色未勾选。
WITH required_permissions AS (
    SELECT 'order:dine-order:query' AS permission
    UNION ALL SELECT 'order:dine-order:create'
    UNION ALL SELECT 'order:dine-order:add-items'
)
SELECT p.permission, m.id AS menu_id, m.name AS menu_name,
       m.status AS menu_status, m.parent_id,
       r.id AS granted_role_id, r.code AS granted_role_code, r.status AS role_status
FROM required_permissions p
LEFT JOIN system_menu m ON m.permission = p.permission AND m.deleted = b'0'
LEFT JOIN system_role_menu rm ON rm.menu_id = m.id AND rm.deleted = b'0'
    AND rm.role_id IN (
        SELECT ur.role_id FROM system_user_role ur
        JOIN system_users u ON u.id = ur.user_id AND u.deleted = b'0'
        WHERE u.username = @staff_login AND ur.deleted = b'0'
    )
LEFT JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
ORDER BY p.permission, m.id, r.id;

-- 查看他人订单需要 query-all；默认服务员仅查看本人代下订单。
-- 不因查不到他人订单就补全店查询、改单、结账或收款权限。
-- 5. 仅统计订单归属，不输出顾客、商品或收款明细；不代表今日工作台统计。
SELECT o.shop_id, COUNT(*) AS dine_order_count,
       SUM(CASE WHEN o.server_id = u.id THEN 1 ELSE 0 END) AS own_order_count,
       SUM(CASE WHEN o.order_state BETWEEN 10 AND 60 THEN 1 ELSE 0 END) AS active_order_count,
       SUM(CASE WHEN o.server_id = u.id AND o.order_state BETWEEN 10 AND 60
                THEN 1 ELSE 0 END) AS own_active_order_count
FROM system_users u
JOIN yshop_store_order o ON o.dine_type = 1 AND o.deleted = b'0'
WHERE u.username = @staff_login AND u.deleted = b'0'
GROUP BY o.shop_id;
