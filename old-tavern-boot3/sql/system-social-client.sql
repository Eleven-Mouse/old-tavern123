-- 补漏：system_social_client 表（芋道框架表，yixiang-drink-open-full.sql 初始化时缺失）
-- 桌码小程序码生成（SocialClientServiceImpl.getWxMaService）依赖此表读取微信小程序配置。
-- 在 drink-open 库执行本文件后，重新打开后台"桌面管理 → 二维码"即可。

CREATE TABLE IF NOT EXISTS `system_social_client` (
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    `name`          varchar(255) NOT NULL DEFAULT ''     COMMENT '应用名',
    `social_type`   tinyint      NOT NULL DEFAULT 0      COMMENT '社交平台的类型（34=WECHAT_MINI_APP）',
    `user_type`     tinyint      NOT NULL DEFAULT 0      COMMENT '用户类型（1=会员）',
    `client_id`     varchar(255) NOT NULL DEFAULT ''     COMMENT '客户端编号（小程序 appid）',
    `client_secret` varchar(255) NOT NULL DEFAULT ''     COMMENT '客户端密钥（小程序 secret）',
    `agent_id`      varchar(255)          DEFAULT ''     COMMENT '代理编号',
    `status`        tinyint      NOT NULL DEFAULT 0      COMMENT '状态（0=开启）',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `creator`       varchar(64)           DEFAULT ''     COMMENT '创建者',
    `updater`       varchar(64)           DEFAULT ''     COMMENT '更新者',
    `deleted`       bit(1)       NOT NULL DEFAULT b'0'   COMMENT '是否删除',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB COMMENT '社交客户端表';

-- 预置微信小程序配置（会员端，social_type=34 WECHAT_MINI_APP）
-- 注意：当前 client_id/secret 与 application-local.yaml 的 wx.miniapp 保持一致。
-- 换小程序账号时，直接 UPDATE 这两列（或走管理端"系统管理-三方登录"页面修改）。
INSERT INTO `system_social_client`
    (`name`, `social_type`, `user_type`, `status`, `client_id`, `client_secret`, `agent_id`)
SELECT '微信小程序（会员端）', 34, 1, 0,
       'wxf955846236efa8fc', '19aba440435eed11249712604537ea62', ''
WHERE NOT EXISTS (
    SELECT 1 FROM `system_social_client`
    WHERE `social_type` = 34 AND `user_type` = 1 AND `deleted` = 0
);
