package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffShopScopeTest {
    private final StoreShopApi shops = mock(StoreShopApi.class);
    private final StaffShopScope scope = new StaffShopScope(shops);

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private void login(Integer userType, Long shopId) {
        var user = new LoginUser().setId(3L).setUserType(userType).setShopId(shopId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @Test void unboundAdminWithoutRequestedShopFallsBackToSingleShop() {
        login(2, null);
        when(shops.requireSingleShopId()).thenReturn(1L);
        assertEquals(1L, scope.resolve(null));
        assertEquals(1L, scope.resolve(0L));
        verify(shops, times(2)).requireSingleShopId();
    }

    @Test void unboundAdminWithRequestedShopUsesRequestedWithoutFallback() {
        login(2, null);
        assertEquals(42L, scope.resolve(42L));
        verify(shops, never()).requireSingleShopId();
    }

    @Test void boundAdminKeepsBindingAndRejectsOtherShop() {
        login(2, 7L);
        assertEquals(7L, scope.resolve(null));
        assertEquals(7L, scope.resolve(7L));
        verify(shops, never()).requireSingleShopId();
        assertThrows(ServiceException.class, () -> scope.resolve(9L));
    }

    @Test void memberOrAnonymousIsRejected() {
        login(1, 7L);
        assertThrows(ServiceException.class, () -> scope.resolve(null));
        SecurityContextHolder.clearContext();
        assertThrows(ServiceException.class, () -> scope.resolve(null));
    }

    @Test void missingShopConfigurationPropagatesStoreError() {
        login(2, null);
        when(shops.requireSingleShopId()).thenThrow(new ServiceException(400, "尚未配置店铺，请先在后台维护店铺"));
        assertThrows(ServiceException.class, () -> scope.resolve(null));
    }
}
