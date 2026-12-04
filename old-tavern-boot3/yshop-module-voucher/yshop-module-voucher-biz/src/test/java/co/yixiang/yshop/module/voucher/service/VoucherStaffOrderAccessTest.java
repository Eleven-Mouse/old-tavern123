package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VoucherStaffOrderAccessTest {
    final VoucherRegistrationMapper orders=mock(VoucherRegistrationMapper.class);
    final PermissionApi permissions=mock(PermissionApi.class);
    final VoucherStaffOrderAccessService access=new VoucherStaffOrderAccessService(orders,permissions);
    final LoginUser user=new LoginUser().setId(1L).setUserType(2).setShopId(3L);
    @Test void sameShopOrderStillRequiresOwnershipOrExplicitAllPermission() {
        when(orders.orderShop(10L)).thenReturn(3L);
        when(orders.orderServer(10L)).thenReturn(2L);
        assertThrows(ServiceException.class,()->access.requireOrder(user,10L));
        when(orders.orderServer(10L)).thenReturn(1L);
        assertDoesNotThrow(()->access.requireOrder(user,10L));
        when(orders.orderServer(10L)).thenReturn(2L);
        when(permissions.hasAnyPermissions(1L,"order:dine-order:query-all")).thenReturn(true);
        assertDoesNotThrow(()->access.requireOrder(user,10L));
    }
    @Test void memberAndOtherShopAreRejected() {
        assertThrows(ServiceException.class,()->access.requireOrder(new LoginUser().setId(1L).setUserType(1),10L));
        when(orders.orderShop(10L)).thenReturn(4L);
        assertThrows(ServiceException.class,()->access.requireOrder(user,10L));
        verifyNoInteractions(permissions);
    }
}
