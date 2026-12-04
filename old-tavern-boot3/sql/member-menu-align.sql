-- 已有库的会员菜单专用修正，可重复执行；先备份 system_menu，执行后退出登录重新登录。
-- 复用六个现有页面，不修改业务接口、不删除菜单/标签数据、不新增角色授权。
START TRANSACTION;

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

-- 拥有全部会员菜单权限的账号应按此顺序看到六项；受限角色仍按原有授权展示。
SELECT id, name, sort, path, component
FROM system_menu
WHERE parent_id = 2176 AND type = 2 AND visible = b'1' AND deleted = b'0' AND status = 0
ORDER BY sort, id;
