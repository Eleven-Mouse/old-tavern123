package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.dataobject.VoucherRedeemLogDO;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherRedeemLogMapper;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VoucherRegistrationTest {
    final VoucherRegistrationMapper requests = mock(VoucherRegistrationMapper.class);
    final VoucherRedeemLogMapper logs = mock(VoucherRedeemLogMapper.class);
    final VoucherService vouchers = mock(VoucherService.class);
    final VoucherRegistrationService service = new VoucherRegistrationService(requests, logs, vouchers);
    final LoginUser staff = new LoginUser().setId(1L).setUserType(2).setShopId(3L);
    @BeforeEach void setupAccess() {
        org.springframework.test.util.ReflectionTestUtils.setField(service,"access",mock(VoucherStaffOrderAccessService.class));
    }
    @Test void everyPlatformRemainsExplicitlyDisabledAndCannotDeduct() {
        assertEquals(4, service.capabilities().size());
        service.capabilities().forEach(c -> { assertEquals(false, c.get("redeemEnabled")); assertTrue(c.get("message").toString().contains("不抵扣")); });
        verifyNoInteractions(requests, logs, vouchers);
    }
    @Test void memberCannotReadEmployeeRegistrationResult() {
        assertThrows(ServiceException.class, () -> service.result("id", new LoginUser().setId(1L).setUserType(1)));
        assertThrows(ServiceException.class, () -> service.result("id", null)); verifyNoInteractions(requests);
    }
    @Test void lostResponseCanRecoverOnlyOwnPendingRecord() {
        var entry = new VoucherRegistrationMapper.Entry(); entry.setOperatorId(1L); entry.setLogId(7L);
        when(requests.find("id")).thenReturn(entry);
        when(logs.selectById(7L)).thenReturn(VoucherRedeemLogDO.builder().id(7L).orderId(11L).action(5).amount(BigDecimal.TEN).build());
        var result = service.result("id", staff);
        assertEquals("REGISTERED", result.get("status")); assertEquals(BigDecimal.ZERO, result.get("deductedAmount"));
        assertThrows(ServiceException.class, () -> service.result("id", new LoginUser().setId(2L).setUserType(2)));
        verifyNoInteractions(vouchers);
    }
    @Test void absentOrIncompleteRegistrationNeverReportsSuccess() {
        assertEquals("NOT_FOUND", service.result("missing", staff).get("status"));
        var row = new VoucherRegistrationMapper.Entry(); row.setOperatorId(1L); when(requests.find("unknown")).thenReturn(row);
        assertEquals("UNKNOWN", service.result("unknown", staff).get("status"));
    }
    @Test void wrongPlatformOrForeignOrderRejectedBeforeLegacyWrite() {
        var req = new VoucherCheckReqVO(); req.setPlatform("auto"); req.setOrderId(11L);
        assertThrows(ServiceException.class, () -> service.register(req, staff));
        req.setPlatform("douyin"); when(requests.orderShop(11L)).thenReturn(9L);
        assertThrows(ServiceException.class, () -> service.register(req, staff)); verifyNoInteractions(vouchers);
    }
    @Test void oldCancellationCannotChangeLocalMoneyWithoutPlatformReceipt() {
        var service = new VoucherServiceImpl();
        assertThrows(ServiceException.class, () -> service.cancel(new VoucherCancelReqVO(), 1L));
    }
}
