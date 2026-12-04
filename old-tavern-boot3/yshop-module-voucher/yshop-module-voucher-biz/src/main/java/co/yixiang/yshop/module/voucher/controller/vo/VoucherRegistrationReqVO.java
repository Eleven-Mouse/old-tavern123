package co.yixiang.yshop.module.voucher.controller.vo;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** 新登记端点的边界校验，不收紧旧VO。 */
public class VoucherRegistrationReqVO extends VoucherCheckReqVO {
    @Override @Size(max=512) public String getVoucherCode() { return super.getVoucherCode(); }
    @Override @Size(min=16,max=64) @Pattern(regexp="[A-Za-z0-9-]+") public String getRequestId() { return super.getRequestId(); }
    @Override @NotNull @Pattern(regexp="douyin|dianping|meituan|other") public String getPlatform() { return super.getPlatform(); }
    @Override @Positive public Long getOrderId() { return super.getOrderId(); }
    @Override @Digits(integer=8,fraction=2) public BigDecimal getAmount() { return super.getAmount(); }
}
