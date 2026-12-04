-- 积分管理独立菜单；前置：既有会员菜单及 20261026-member-operation.sql。
-- 先备份 system_menu/system_role_menu，在独立测试环境演练；不连接营业库。
-- 可重复执行；沿用会员列表角色的菜单访问，不增加积分操作权限、不修改积分或订单。
-- 回退：隐藏新增积分菜单并回退前端；保留所有积分/兑换记录，按备份恢复菜单配置。
START TRANSACTION;
INSERT INTO system_menu
(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '积分管理','',2,7,2176,'points','ep:Coin','mall/member/points/index','MemberPoints',0,b'1',b'1',b'1','1','1',b'0'
WHERE EXISTS (SELECT 1 FROM system_menu WHERE id=2176 AND deleted=b'0')
AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=2176 AND path='points' AND deleted=b'0');
INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
SELECT DISTINCT rm.role_id,m.id,'1','1',b'0'
FROM system_role_menu rm
JOIN system_menu m ON m.parent_id=2176 AND m.path='points' AND m.component='mall/member/points/index' AND m.deleted=b'0'
WHERE rm.menu_id=2183 AND rm.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu target WHERE target.role_id=rm.role_id AND target.menu_id=m.id AND target.deleted=b'0');
COMMIT;
-- 核对 parent_id/path/component 后刷新权限缓存并重新登录。
SELECT id,name,parent_id,path,component FROM system_menu WHERE parent_id=2176 AND path='points' AND deleted=b'0';
