-- 独立测试环境先备份并演练；存量库先执行本脚本，再部署本轮会员代码。
-- 预检只返回会员 ID 与数量，不输出手机号原文；有重复时停止，由授权人员核对身份，不自动合并。
SELECT MIN(id) AS first_member_id, COUNT(*) AS duplicate_count
FROM yshop_user WHERE NULLIF(TRIM(mobile), '') IS NOT NULL
GROUP BY TRIM(mobile) HAVING COUNT(*) > 1;

DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_member_identity_gift$$
CREATE PROCEDURE migrate_member_identity_gift()
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
               AND table_name = 'yshop_user' AND index_name = 'uk_user_mobile')
       AND NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
               AND table_name = 'yshop_user' AND index_name = 'uk_user_mobile'
               GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(non_unique) = 0
               AND MAX(column_name) = 'mobile' AND MAX(sub_part) IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected uk_user_mobile definition';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
               AND table_name = 'yshop_member_gift' AND index_name = 'uk_member_gift_request')
       AND NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
               AND table_name = 'yshop_member_gift' AND index_name = 'uk_member_gift_request'
               GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(non_unique) = 0
               AND MAX(column_name) = 'request_id' AND MAX(sub_part) IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected uk_member_gift_request definition';
    END IF;
    IF EXISTS (SELECT 1 FROM yshop_user WHERE NULLIF(TRIM(mobile), '') IS NOT NULL
               GROUP BY TRIM(mobile) HAVING COUNT(*) > 1) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate mobile identities; manual verification required';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
                   AND table_name = 'yshop_user' AND index_name = 'uk_user_mobile') THEN
        UPDATE yshop_user SET mobile = NULLIF(TRIM(mobile), '');
        ALTER TABLE yshop_user ADD UNIQUE KEY uk_user_mobile (mobile);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
                   AND table_name = 'yshop_member_gift' AND column_name = 'request_id') THEN
        ALTER TABLE yshop_member_gift ADD COLUMN request_id varchar(64)
            CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT '人工发放幂等编号';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
                   AND table_name = 'yshop_member_gift' AND index_name = 'uk_member_gift_request') THEN
        ALTER TABLE yshop_member_gift ADD UNIQUE KEY uk_member_gift_request (request_id);
    END IF;
END$$
CALL migrate_member_identity_gift()$$
DROP PROCEDURE migrate_member_identity_gift$$
DELIMITER ;

-- 汇总差异仅供核对，不覆盖历史业务数据。
SELECT u.id, u.gift_remain, COALESCE(g.amount, 0) AS active_gift_amount
FROM yshop_user u LEFT JOIN (
    SELECT member_id, SUM(remain_amount) AS amount FROM yshop_member_gift
    WHERE status = 0 AND deleted = 0 AND remain_amount > 0 AND expire_time > NOW() GROUP BY member_id
) g ON u.id = g.member_id WHERE u.gift_remain <> COALESCE(g.amount, 0);

-- 可重复执行。MySQL DDL 不支持整体事务回滚，失败后先核对已完成步骤。
-- 回退应用时保留新增列、唯一索引和订单/权益记录，不回灌旧备份覆盖发布后订单。
-- mobile 空字符串规范化为 NULL；如需恢复原表示，仅按发布前备份逐行核对，不批量改写。
