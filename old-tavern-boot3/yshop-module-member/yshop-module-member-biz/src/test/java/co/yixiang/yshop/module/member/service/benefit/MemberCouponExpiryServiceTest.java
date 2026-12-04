package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.coupon.api.expiry.CouponExpiryApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberCouponExpiryServiceTest {
    @InjectMocks private MemberCouponExpiryService service;
    @Mock private CouponExpiryApi couponExpiryApi;

    @Test
    void getReminders_shouldKeepCustomerOwnershipAndTodayBoundary() {
        when(couponExpiryApi.findExpiring(any(), any(), eq(1L))).thenReturn(List.of());

        service.getReminders(0, 1L);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(couponExpiryApi).findExpiring(start.capture(), end.capture(), eq(1L));
        assertEquals(start.getValue().toLocalDate().plusDays(1).atStartOfDay(), end.getValue());
    }
}
