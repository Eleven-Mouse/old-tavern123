package co.yixiang.yshop.module.voucher.platform;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface VoucherPlatform {
    String platform();
    VoucherVerifyResult verify(String voucherCode);
    record VoucherVerifyResult(String productName, BigDecimal amount, LocalDateTime expireTime, String requestId) { }
}
