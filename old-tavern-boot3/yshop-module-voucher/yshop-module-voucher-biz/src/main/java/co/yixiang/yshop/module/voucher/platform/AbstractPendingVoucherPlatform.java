package co.yixiang.yshop.module.voucher.platform;

import java.math.BigDecimal;
/** 商户尚未完成平台授权时，仅持久化本地待核对记录，绝不伪造平台核销成功。 */
abstract class AbstractPendingVoucherPlatform implements VoucherPlatform {
    @Override public VoucherVerifyResult verify(String voucherCode) { return new VoucherVerifyResult("待平台核对", BigDecimal.ZERO, null, null); }
}
