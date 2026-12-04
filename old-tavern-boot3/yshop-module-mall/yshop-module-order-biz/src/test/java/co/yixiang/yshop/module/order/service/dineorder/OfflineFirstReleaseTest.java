package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderServiceImpl;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfflineFirstReleaseTest {
    @Mock private StoreOrderMapper orders;
    private final PayServiceManager payments = mock(PayServiceManager.class);
    @Spy private DinePaymentGateway gateway = new DinePaymentGateway(payments);
    @InjectMocks private DineCheckoutService single;
    @InjectMocks private DineTableCheckoutService table;
    @InjectMocks private AppStoreOrderServiceImpl legacy;

    @Test
    void allNewOnlineEntrypointsRejectBeforeReadingOrLockingOrders() {
        assertThrows(ServiceException.class, () -> single.startOnline(null));
        assertThrows(ServiceException.class, () -> table.online(null));
        assertThrows(ServiceException.class, () -> legacy.pay(1L, null));
        verifyNoInteractions(orders, payments);
    }

    @Test
    void onlineRequiresExplicitConfigurationInsteadOfChannelPresence() {
        assertThrows(ServiceException.class, gateway::requireOnlinePaymentEnabled);
        ReflectionTestUtils.setField(gateway, "onlinePaymentEnabled", true);
        assertDoesNotThrow(gateway::requireOnlinePaymentEnabled);
        verifyNoInteractions(payments);
    }
}
