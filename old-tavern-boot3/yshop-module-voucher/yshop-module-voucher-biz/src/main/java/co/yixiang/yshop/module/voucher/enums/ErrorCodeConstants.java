package co.yixiang.yshop.module.voucher.enums;

import co.yixiang.yshop.framework.common.exception.ErrorCode;

public interface ErrorCodeConstants {
    ErrorCode VOUCHER_NOT_EXISTS = new ErrorCode(1008011000, "券码不存在");
    ErrorCode VOUCHER_EXPIRED = new ErrorCode(1008011001, "券已过期");
    ErrorCode VOUCHER_AMOUNT_INVALID = new ErrorCode(1008011002, "核销金额超出券剩余金额或订单应收金额");
    ErrorCode VOUCHER_CANCEL_INVALID = new ErrorCode(1008011003, "该核销记录不能取消");
    ErrorCode VOUCHER_ORDER_INVALID = new ErrorCode(1008011004, "仅允许关联未结账的堂食订单");
}
