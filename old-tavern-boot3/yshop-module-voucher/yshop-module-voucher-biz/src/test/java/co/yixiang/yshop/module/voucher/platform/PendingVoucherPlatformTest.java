package co.yixiang.yshop.module.voucher.platform;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PendingVoucherPlatformTest {

    @Test
    void shouldNotPretendThatUnconfiguredDouyinVoucherWasVerified() {
        VoucherPlatform.VoucherVerifyResult result = new DouyinVoucherPlatform().verify("dy-test-code");

        assertEquals("douyin", new DouyinVoucherPlatform().platform());
        assertEquals(BigDecimal.ZERO, result.amount());
        assertNull(result.requestId());
        assertEquals("待平台核对", result.productName());
    }
}
