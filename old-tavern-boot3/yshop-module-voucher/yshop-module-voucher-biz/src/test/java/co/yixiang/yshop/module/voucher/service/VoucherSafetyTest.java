package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.voucher.controller.vo.VoucherCheckReqVO;
import co.yixiang.yshop.module.voucher.dal.dataobject.VoucherCheckDO;
import co.yixiang.yshop.module.voucher.dal.dataobject.VoucherRedeemLogDO;
import co.yixiang.yshop.module.voucher.dal.mysql.*;
import co.yixiang.yshop.module.voucher.platform.DouyinVoucherPlatform;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VoucherSafetyTest {
    private final VoucherServiceImpl service = new VoucherServiceImpl();
    private final VoucherCheckMapper checks = mock(VoucherCheckMapper.class);
    private final VoucherRedeemLogMapper logs = mock(VoucherRedeemLogMapper.class);
    private final VoucherOrderMapper orders = mock(VoucherOrderMapper.class);

    @BeforeEach
    void setup() {
        TransactionSynchronizationManager.initSynchronization();
        ReflectionTestUtils.setField(service, "checkMapper", checks);
        ReflectionTestUtils.setField(service, "logMapper", logs);
        ReflectionTestUtils.setField(service, "orderMapper", orders);
        ReflectionTestUtils.setField(service, "platforms", List.of(new DouyinVoucherPlatform()));
        when(orders.countUnsettledDineOrder(11L)).thenReturn(1);
        when(orders.selectPayable(11L)).thenReturn(new BigDecimal("80.00"));
    }

    @AfterEach void cleanupTransaction() { TransactionSynchronizationManager.clearSynchronization(); }

    @Test
    void unknownVoucher_shouldOnlyRegisterPendingAndNeverDeduct() {
        when(checks.insert(any(VoucherCheckDO.class))).thenAnswer(call -> {
            ((VoucherCheckDO) call.getArgument(0)).setId(7L); return 1;
        });
        VoucherRedeemLogDO log = service.check(request(), 3L);
        assertEquals(5, log.getAction());
        assertEquals(5, log.getBeforeStatus());
        assertEquals(5, log.getAfterStatus());
        assertEquals(new BigDecimal("20.00"), log.getAmount());
        assertTrue(log.getReason().contains("未抵扣"));
        verify(orders, never()).addVoucherAmount(anyLong(), any());
        verify(checks, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void importedOrMarkedVerifiedVoucher_shouldStillRequireRealPlatformRedemption() {
        VoucherCheckDO voucher = VoucherCheckDO.builder().id(7L).voucherCode("DY-test").status(0)
                .verifyStatus(1).usedAmount(BigDecimal.ZERO).voucherAmount(new BigDecimal("100.00")).build();
        when(checks.selectOne(any(Wrapper.class))).thenReturn(voucher);
        assertEquals(5, service.check(request(), 3L).getAction());
        assertEquals(BigDecimal.ZERO, voucher.getUsedAmount());
        verify(orders, never()).addVoucherAmount(anyLong(), any());
    }

    @Test
    void retry_shouldReturnSamePendingLogWithoutWritingAgain() {
        VoucherRedeemLogDO prior = VoucherRedeemLogDO.builder().voucherCheckId(7L).action(5).operatorId(3L)
                .orderId(11L).amount(new BigDecimal("20.00")).build();
        when(logs.selectOne(any(Wrapper.class))).thenReturn(prior);
        when(checks.selectById(7L)).thenReturn(VoucherCheckDO.builder().voucherCode("DY-test").build());
        assertSame(prior, service.check(request(), 3L));
        verify(logs, never()).insert(any(VoucherRedeemLogDO.class));
        verifyNoInteractions(orders);
        assertThrows(ServiceException.class, () -> service.check(request(), 4L));
        VoucherCheckReqVO changed = request(); changed.setAmount(new BigDecimal("30.00"));
        assertThrows(ServiceException.class, () -> service.check(changed, 3L));
    }

    @Test
    void invalidOrder_shouldRejectBeforeCreatingVoucher() {
        when(orders.countUnsettledDineOrder(11L)).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.check(request(), 3L));
        verifyNoInteractions(checks);
    }

    private VoucherCheckReqVO request() {
        VoucherCheckReqVO req = new VoucherCheckReqVO();
        req.setVoucherCode("DY-test"); req.setOrderId(11L); req.setPlatform("auto");
        req.setAmount(new BigDecimal("20.00")); req.setRequestId("pending-1");
        return req;
    }
}
