-- 独立测试库演练并备份后执行；须先完成单店迁移。
-- MySQL DDL 会隐式提交，不可依赖 ROLLBACK 撤销；不删除、合并会员或订单。
DROP PROCEDURE IF EXISTS migrate_wechat_login_identity;
DELIMITER $$
CREATE PROCEDURE migrate_wechat_login_identity()
BEGIN
    IF EXISTS (
        SELECT 1 FROM yshop_user
        WHERE NULLIF(TRIM(routine_openid), '') IS NOT NULL
        GROUP BY CAST(TRIM(routine_openid) AS BINARY)
        HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate WeChat identities; review accounts before migration';
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'yshop_user'
          AND index_name = 'uk_user_routine_openid')
       AND NOT EXISTS (SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'yshop_user'
          AND index_name = 'uk_user_routine_openid'
        GROUP BY index_name HAVING MAX(non_unique) = 0 AND COUNT(*) = 1
          AND MAX(column_name) = 'routine_openid' AND MAX(sub_part) IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected uk_user_routine_openid definition';
    END IF;

    UPDATE yshop_user SET routine_openid = NULLIF(TRIM(routine_openid), '')
    WHERE routine_openid IS NOT NULL;
    ALTER TABLE yshop_user MODIFY routine_openid VARCHAR(100)
        CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '小程序openid';
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'yshop_user'
          AND index_name = 'uk_user_routine_openid') THEN
        ALTER TABLE yshop_user ADD UNIQUE KEY uk_user_routine_openid (routine_openid);
    END IF;
END$$
DELIMITER ;
CALL migrate_wechat_login_identity();
DROP PROCEDURE migrate_wechat_login_identity;
