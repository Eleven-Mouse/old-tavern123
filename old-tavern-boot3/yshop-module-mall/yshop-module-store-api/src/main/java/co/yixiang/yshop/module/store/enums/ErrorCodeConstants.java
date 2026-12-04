package co.yixiang.yshop.module.store.enums;

import co.yixiang.yshop.framework.common.exception.ErrorCode;

public interface ErrorCodeConstants {
    ErrorCode SHOP_NOT_EXISTS = new ErrorCode(1008016000, "门店管理不存在");
    ErrorCode WEB_PRINT_NOT_EXISTS = new ErrorCode(1008016001, "易联云打印机不存在");
    ErrorCode STORE_REVENUE_NOT_EXISTS = new ErrorCode(1008016002, "店铺收支明细不存在");
    ErrorCode WITHDRAWAL_NOT_EXISTS = new ErrorCode(1008016003, "提现管理不存在");
    ErrorCode USER_BANK_NOT_EXISTS = new ErrorCode(1008016004, "提现账户不存在");

    // ========== 桌台（阶段1）1008016100 起 ==========
    ErrorCode TABLE_NOT_EXISTS = new ErrorCode(1008016100, "桌台不存在");
    ErrorCode TABLE_CODE_DUPLICATE = new ErrorCode(1008016101, "桌号已存在");
    ErrorCode TABLE_QR_TOKEN_INVALID = new ErrorCode(1008016102, "桌码无效，请联系服务员");
    ErrorCode TABLE_HAS_UNSETTLED_ORDER = new ErrorCode(1008016103, "桌台存在未结账订单，无法删除");
    ErrorCode TABLE_TARGET_NOT_EMPTY = new ErrorCode(1008016104, "目标桌台非空台，无法操作");
    ErrorCode TABLE_OPERATE_INVALID = new ErrorCode(1008016105, "桌台操作类型不合法");
    ErrorCode TABLE_QR_GENERATE_FAIL = new ErrorCode(1008016106, "桌码生成失败，请检查小程序配置");
    ErrorCode TABLE_ORDER_STATE_INVALID = new ErrorCode(1008016107, "桌台关联订单状态异常");
    ErrorCode TABLE_SESSION_INVALID = new ErrorCode(1008016108, "桌台会话已失效，请重新扫码");

    // ========== 会员预订（阶段4）1008016200 起 ==========
    ErrorCode RESERVATION_CONTENT_INVALID = new ErrorCode(1008016200, "预订内容不完整");
    ErrorCode RESERVATION_STATUS_INVALID = new ErrorCode(1008016201, "预订状态不可变更");
}
