-- 统一会员标签库。前置：20261026-member-operation.sql。
-- 先停止会员／标签写入，备份会员标签、资格、经营流水及菜单权限，在独立 MySQL 演练。
-- DDL 不能整份回滚；重复执行不覆盖人工维护的名称、范围或停用状态。
DELIMITER $$
DROP PROCEDURE IF EXISTS precheck_member_tag_catalog$$
CREATE PROCEDURE precheck_member_tag_catalog()
BEGIN
  IF EXISTS(SELECT 1 FROM yshop_member_tag WHERE CHAR_LENGTH(TRIM(tag))=0 OR CHAR_LENGTH(tag)>30 OR BINARY tag<>BINARY TRIM(tag) OR customer_visible NOT IN(0,1)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid historical tags: reconcile names and visibility before migration';
  END IF;
END$$
CALL precheck_member_tag_catalog()$$
DROP PROCEDURE precheck_member_tag_catalog$$
DELIMITER ;

CREATE TABLE IF NOT EXISTS yshop_member_tag_definition (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 name VARCHAR(30) COLLATE utf8mb4_unicode_ci NOT NULL,
 customer_visible TINYINT NOT NULL DEFAULT 0, enabled TINYINT NOT NULL DEFAULT 1,
 version INT NOT NULL DEFAULT 0, operator_id BIGINT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uk_tag_definition_name_scope(name,customer_visible)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS yshop_member_tag_definition_log (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, definition_id BIGINT NOT NULL,
 before_payload TEXT NOT NULL, payload TEXT NOT NULL, operator_id BIGINT NOT NULL, create_time DATETIME NOT NULL,
 KEY idx_tag_definition_log(definition_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @tag_catalog_ddl=IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_tag' AND COLUMN_NAME='definition_id'),
 'SELECT 1','ALTER TABLE yshop_member_tag ADD COLUMN definition_id BIGINT NULL COMMENT ''统一标签定义''');
PREPARE tag_catalog_stmt FROM @tag_catalog_ddl;
EXECUTE tag_catalog_stmt;
DEALLOCATE PREPARE tag_catalog_stmt;

INSERT INTO yshop_member_tag_definition(name,customer_visible)
SELECT DISTINCT t.tag,t.customer_visible FROM yshop_member_tag t
WHERE t.definition_id IS NULL AND NOT EXISTS(SELECT 1 FROM yshop_member_tag_definition d WHERE d.name=t.tag COLLATE utf8mb4_unicode_ci AND d.customer_visible=t.customer_visible);
-- 存量 tag 列排序规则可能为库默认 utf8mb4_0900_ai_ci，与定义表 utf8mb4_unicode_ci 比较时须显式统一。
UPDATE yshop_member_tag t JOIN yshop_member_tag_definition d ON d.name=t.tag COLLATE utf8mb4_unicode_ci AND d.customer_visible=t.customer_visible
SET t.definition_id=d.id WHERE t.definition_id IS NULL;

SET @tag_catalog_ddl=IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_tag' AND INDEX_NAME='uk_member_tag_definition'),
 'SELECT 1','ALTER TABLE yshop_member_tag ADD UNIQUE KEY uk_member_tag_definition(member_id,definition_id)');
PREPARE tag_catalog_stmt FROM @tag_catalog_ddl;
EXECUTE tag_catalog_stmt;
DEALLOCATE PREPARE tag_catalog_stmt;
SET @tag_catalog_ddl=IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='yshop_member_tag' AND INDEX_NAME='uk_member_tag'),
 'ALTER TABLE yshop_member_tag DROP INDEX uk_member_tag','SELECT 1');
PREPARE tag_catalog_stmt FROM @tag_catalog_ddl;
EXECUTE tag_catalog_stmt;
DEALLOCATE PREPARE tag_catalog_stmt;

INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,status,visible,keep_alive,always_show,creator,updater,deleted)
SELECT '维护标签库','member:tag:manage',3,3,2382,'','',0,b'1',b'1',b'1','1','1',b'0'
WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='member:tag:manage' AND deleted=0);
-- 仅为已存在的超级管理员／店长增加查询、贴标和维护权限；不扩展普通员工权限。
INSERT INTO system_role_menu(role_id,menu_id,creator,updater,deleted)
SELECT r.id,m.id,'1','1',b'0' FROM system_role r JOIN system_menu m
 ON (m.id=2382 OR m.permission IN ('member:tag:manage','member:tag:query','member:tag:set')) AND m.deleted=0
WHERE r.code IN ('super_admin','manager') AND r.status=0 AND r.deleted=0
AND NOT EXISTS(SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id AND rm.menu_id=m.id AND rm.deleted=0);

SELECT COUNT(*) AS unlinked_tags FROM yshop_member_tag WHERE definition_id IS NULL;
SELECT id,name,code FROM system_role WHERE deleted=0 AND status=0 AND code IN ('super_admin','manager');
-- 回退：关闭新写入口并前向修复，保留定义、绑定和审计；不得回退到自由创建标签的旧写逻辑。
-- 禁止使用旧库覆盖发布后的经营、积分或订单记录。退出重新登录刷新菜单及权限缓存。
