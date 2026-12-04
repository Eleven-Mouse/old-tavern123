-- 旧约酒馆单店迁移，适用 MySQL 8。先备份、停应用及任务，再选择正确数据库执行。
-- 不删除订单、会员、支付和审计历史；预检不通过时禁止继续执行。
-- DDL 会隐式提交，不能用事务回滚；中途故障须从备份恢复或检查结构后重跑。
-- 不使用客户端的“遇到错误继续执行”选项。本文件不负责清空 Redis。
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_old_tavern_single_store$$
CREATE PROCEDURE migrate_old_tavern_single_store()
BEGIN
    DECLARE finished INT DEFAULT 0;
    DECLARE current_table VARCHAR(64);
    DECLARE current_index VARCHAR(64);
    DECLARE remaining_columns TEXT;
    DECLARE nonnull_columns TEXT;
    DECLARE index_kind VARCHAR(16);
    DECLARE is_unique INT;
    DECLARE conflict_message VARCHAR(128);
    DECLARE affected INT DEFAULT 1;
    DECLARE old_concat_limit BIGINT DEFAULT @@session.group_concat_max_len;
    DECLARE tables_cursor CURSOR FOR
        SELECT table_name FROM information_schema.columns
        WHERE table_schema = DATABASE() AND column_name = 'tenant_id'
          AND table_name NOT IN ('system_tenant', 'system_tenant_package')
        ORDER BY table_name;
    DECLARE indexes_cursor CURSOR FOR
        SELECT table_name, index_name, columns_sql, nonnull_sql, unique_index, index_type
        FROM single_store_index_plan ORDER BY table_name, index_name;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET finished = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET SESSION group_concat_max_len = old_concat_limit;
        RESIGNAL;
    END;

    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '请先选择旧约酒馆数据库';
    END IF;
    SET SESSION group_concat_max_len = 65535;
    IF (SELECT COUNT(*) FROM information_schema.tables
        WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
          AND table_name IN ('system_role', 'system_menu', 'system_role_menu', 'infra_codegen_table', 'infra_codegen_column')) <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '缺少系统权限或代码生成基础表，请先核对旧库版本';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.columns c JOIN information_schema.tables t
          ON c.table_schema = t.table_schema AND c.table_name = t.table_name
        WHERE c.table_schema = DATABASE() AND c.column_name = 'tenant_id' AND t.table_type <> 'BASE TABLE'
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '存在含租户字段的视图，请先人工评估视图依赖';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.key_column_usage
        WHERE (table_schema = DATABASE() AND column_name = 'tenant_id' AND referenced_table_name IS NOT NULL)
           OR (referenced_table_schema = DATABASE() AND referenced_column_name = 'tenant_id')
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '租户列参与外键，请先人工评估外键依赖';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND column_name = 'tenant_id' AND index_name = 'PRIMARY'
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '租户列参与主键，请先人工评估主键迁移';
    END IF;

    DROP TEMPORARY TABLE IF EXISTS single_store_tenant_values;
    CREATE TEMPORARY TABLE single_store_tenant_values (id BIGINT PRIMARY KEY);
    DROP TEMPORARY TABLE IF EXISTS single_store_index_plan;
    CREATE TEMPORARY TABLE single_store_index_plan (
        table_name VARCHAR(64), index_name VARCHAR(64), columns_sql TEXT,
        nonnull_sql TEXT, unique_index INT, index_type VARCHAR(16)
    );
    -- 只重建含租户列的索引，保留名称、唯一性、列顺序、前缀长度与降序属性。
    INSERT INTO single_store_index_plan
    SELECT s.table_name, s.index_name,
        GROUP_CONCAT(CASE WHEN s.column_name <> 'tenant_id' THEN
            CONCAT('`', REPLACE(s.column_name, '`', '``'), '`',
                IF(s.sub_part IS NULL, '', CONCAT('(', s.sub_part, ')')),
                IF(s.collation = 'D', ' DESC', '')) END ORDER BY s.seq_in_index SEPARATOR ','),
        GROUP_CONCAT(CASE WHEN s.column_name <> 'tenant_id' THEN
            CONCAT('`', REPLACE(s.column_name, '`', '``'), '` IS NOT NULL') END
            ORDER BY s.seq_in_index SEPARATOR ' AND '),
        1 - MAX(s.non_unique), MAX(s.index_type)
    FROM information_schema.statistics s
    JOIN (
        SELECT DISTINCT table_name, index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND column_name = 'tenant_id'
          AND table_name NOT IN ('system_tenant', 'system_tenant_package')
    ) changed ON changed.table_name = s.table_name AND changed.index_name = s.index_name
    WHERE s.table_schema = DATABASE()
    GROUP BY s.table_name, s.index_name;
    IF EXISTS (SELECT 1 FROM single_store_index_plan WHERE index_type <> 'BTREE') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '租户索引含特殊索引类型，请先人工评估';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.statistics s JOIN single_store_index_plan p
          ON p.table_name = s.table_name AND p.index_name = s.index_name
        WHERE s.table_schema = DATABASE() AND s.column_name IS NULL
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '租户索引含特殊索引类型或表达式，请先人工评估';
    END IF;

    -- 全部数据与索引预检完成之后才修改正式表。
    SET finished = 0;
    OPEN tables_cursor;
    tenant_check: LOOP
        FETCH tables_cursor INTO current_table;
        IF finished THEN LEAVE tenant_check; END IF;
        SET @single_store_sql = CONCAT('INSERT IGNORE INTO single_store_tenant_values SELECT DISTINCT tenant_id FROM `',
            REPLACE(current_table, '`', '``'), '` WHERE tenant_id IS NOT NULL');
        PREPARE single_store_stmt FROM @single_store_sql;
        EXECUTE single_store_stmt;
        DEALLOCATE PREPARE single_store_stmt;
    END LOOP;
    CLOSE tables_cursor;
    IF (SELECT COUNT(*) FROM single_store_tenant_values) > 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '存在多个租户的数据，停止迁移；不得自动合并或删除业务数据';
    END IF;
    SET finished = 0;
    OPEN indexes_cursor;
    unique_check: LOOP
        FETCH indexes_cursor INTO current_table, current_index, remaining_columns, nonnull_columns, is_unique, index_kind;
        IF finished THEN LEAVE unique_check; END IF;
        IF is_unique = 1 AND remaining_columns IS NOT NULL THEN
            -- GROUP BY 使用与索引相同的前缀表达式，但不携带排序关键字。
            SET @single_store_sql = CONCAT('SELECT EXISTS(SELECT 1 FROM `', REPLACE(current_table, '`', '``'),
                '` WHERE ', nonnull_columns, ' GROUP BY ', REPLACE(remaining_columns, ' DESC', ''),
                ' HAVING COUNT(*) > 1) INTO @single_store_conflict');
            -- 索引前缀写法 col(n) 不是 GROUP BY 表达式，拒绝自动处理，防止漏检。
            IF remaining_columns REGEXP '\\([0-9]+\\)' THEN
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '租户唯一索引含前缀列，请先人工评估重复数据';
            END IF;
            PREPARE single_store_stmt FROM @single_store_sql;
            EXECUTE single_store_stmt;
            DEALLOCATE PREPARE single_store_stmt;
            IF @single_store_conflict THEN
                SET conflict_message = CONCAT('去租户后唯一键冲突：', current_table, '.', current_index);
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = conflict_message;
            END IF;
        END IF;
    END LOOP;
    CLOSE indexes_cursor;
    IF EXISTS (SELECT 1 FROM system_role WHERE code = 'tenant_admin')
       AND EXISTS (SELECT 1 FROM system_role WHERE code = 'store_admin') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'store_admin 角色编码已占用，请先人工处理角色冲突';
    END IF;

    SET finished = 0;
    OPEN indexes_cursor;
    rebuild_indexes: LOOP
        FETCH indexes_cursor INTO current_table, current_index, remaining_columns, nonnull_columns, is_unique, index_kind;
        IF finished THEN LEAVE rebuild_indexes; END IF;
        SET @single_store_sql = CONCAT('ALTER TABLE `', REPLACE(current_table, '`', '``'), '` DROP INDEX `',
            REPLACE(current_index, '`', '``'), '`',
            IF(remaining_columns IS NULL, '', CONCAT(', ADD ', IF(is_unique, 'UNIQUE ', ''), 'INDEX `',
                REPLACE(current_index, '`', '``'), '` (', remaining_columns, ')')));
        PREPARE single_store_stmt FROM @single_store_sql;
        EXECUTE single_store_stmt;
        DEALLOCATE PREPARE single_store_stmt;
    END LOOP;
    CLOSE indexes_cursor;
    SET finished = 0;
    OPEN tables_cursor;
    remove_columns: LOOP
        FETCH tables_cursor INTO current_table;
        IF finished THEN LEAVE remove_columns; END IF;
        SET @single_store_sql = CONCAT('ALTER TABLE `', REPLACE(current_table, '`', '``'), '` DROP COLUMN tenant_id');
        PREPARE single_store_stmt FROM @single_store_sql;
        EXECUTE single_store_stmt;
        DEALLOCATE PREPARE single_store_stmt;
    END LOOP;
    CLOSE tables_cursor;

    DROP TEMPORARY TABLE IF EXISTS single_store_removed_menus;
    CREATE TEMPORARY TABLE single_store_removed_menus (id BIGINT PRIMARY KEY);
    INSERT IGNORE INTO single_store_removed_menus
        SELECT id FROM system_menu WHERE permission LIKE 'system:tenant:%' OR permission LIKE 'system:tenant-package:%'
            OR component IN ('system/tenant/index', 'system/tenantPackage/index')
            OR (name = '租户管理' AND path = 'tenant');
    -- 用独立的临时副本扩展子菜单，避免 MySQL 临时表不能重复打开的限制。
    DROP TEMPORARY TABLE IF EXISTS single_store_menu_parents;
    CREATE TEMPORARY TABLE single_store_menu_parents (id BIGINT PRIMARY KEY);
    WHILE affected > 0 DO
        DELETE FROM single_store_menu_parents;
        INSERT INTO single_store_menu_parents SELECT id FROM single_store_removed_menus;
        INSERT IGNORE INTO single_store_removed_menus
            SELECT m.id FROM system_menu m JOIN single_store_menu_parents p ON m.parent_id = p.id;
        SET affected = ROW_COUNT();
    END WHILE;
    START TRANSACTION;
    DELETE r FROM system_role_menu r JOIN single_store_removed_menus m ON r.menu_id = m.id;
    DELETE m FROM system_menu m JOIN single_store_removed_menus removed ON m.id = removed.id;
    UPDATE system_role SET code = 'store_admin', name = '门店管理员' WHERE code = 'tenant_admin';
    DELETE FROM infra_codegen_column WHERE column_name = 'tenant_id';
    DELETE c FROM infra_codegen_column c JOIN infra_codegen_table t ON c.table_id = t.id
        WHERE t.table_name IN ('system_tenant', 'system_tenant_package');
    DELETE FROM infra_codegen_table WHERE table_name IN ('system_tenant', 'system_tenant_package');
    COMMIT;
    DROP TABLE IF EXISTS system_tenant_package;
    DROP TABLE IF EXISTS system_tenant;
    DROP TEMPORARY TABLE single_store_tenant_values;
    DROP TEMPORARY TABLE single_store_index_plan;
    DROP TEMPORARY TABLE single_store_removed_menus;
    DROP TEMPORARY TABLE single_store_menu_parents;
    SET SESSION group_concat_max_len = old_concat_limit;
END$$
CALL migrate_old_tavern_single_store()$$
DROP PROCEDURE migrate_old_tavern_single_store$$
DELIMITER ;
