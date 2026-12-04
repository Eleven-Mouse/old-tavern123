-- 存酒管理增量：仅建表，不修改历史业务数据。
-- 执行前核对当前库、表名及结构，完成备份和恢复演练；详细步骤见配套说明。
CREATE TABLE IF NOT EXISTS `yshop_bottle_storage` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL COMMENT '存酒所属会员',
  `name` varchar(100) NOT NULL COMMENT '酒品名称',
  `specification` varchar(100) NOT NULL COMMENT '规格',
  `photo` varchar(512) NOT NULL COMMENT '存酒照片',
  `initial_quantity` int NOT NULL COMMENT '初始瓶数',
  `remaining_quantity` int NOT NULL COMMENT '剩余瓶数',
  `expire_time` datetime NOT NULL COMMENT '到期时间，到达此时即过期',
  `remark` varchar(500) NOT NULL COMMENT '登记备注',
  `operator_id` bigint NOT NULL COMMENT '登记人',
  `create_time` datetime(6) NOT NULL COMMENT '登记时间',
  `request_id` varchar(64) NOT NULL COMMENT '登记幂等编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bottle_storage_request` (`request_id`),
  KEY `idx_bottle_storage_member` (`member_id`, `id`),
  CONSTRAINT `chk_bottle_storage_quantity` CHECK (`initial_quantity` > 0 AND `remaining_quantity` >= 0 AND `remaining_quantity` <= `initial_quantity`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员实物存酒';

CREATE TABLE IF NOT EXISTS `yshop_bottle_withdrawal` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `storage_id` bigint NOT NULL COMMENT '存酒记录',
  `member_id` bigint NOT NULL COMMENT '存酒所属会员',
  `quantity` int NOT NULL COMMENT '取出瓶数',
  `operator_id` bigint NOT NULL COMMENT '取酒登记人',
  `create_time` datetime(6) NOT NULL COMMENT '登记时间',
  `request_id` varchar(64) NOT NULL COMMENT '取酒幂等编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bottle_withdrawal_request` (`request_id`),
  KEY `idx_bottle_withdrawal_storage` (`storage_id`, `id`),
  CONSTRAINT `chk_bottle_withdrawal_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员实物取酒流水';

-- 菜单只登记，不自动给任何角色授权；部署后按职责单独配置权限。
INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '存酒管理','member:bottle-storage:manage',2,8,2176,'bottle-storage','ep:Box','mall/member/bottle/index','MemberBottleStorage',0,b'1',b'1',b'1','1','1',b'0'
WHERE EXISTS(SELECT 1 FROM system_menu WHERE id=2176 AND deleted=b'0')
AND NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='member:bottle-storage:manage' AND deleted=b'0');
