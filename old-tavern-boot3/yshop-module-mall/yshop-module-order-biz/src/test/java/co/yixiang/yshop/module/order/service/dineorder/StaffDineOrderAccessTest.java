package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.table.TableLookupApi;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffDineOrderAccessTest {
    private final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    private final TableLookupApi tables = mock(TableLookupApi.class);
    private final StaffDineOrderAccessService access = new StaffDineOrderAccessService(orders, tables);
    private final co.yixiang.yshop.module.system.api.permission.PermissionApi permissions = mock(co.yixiang.yshop.module.system.api.permission.PermissionApi.class);
    @BeforeEach void setup() { org.springframework.test.util.ReflectionTestUtils.setField(access, "permissions", permissions);
        org.springframework.test.util.ReflectionTestUtils.setField(access, "runtime", mock(co.yixiang.yshop.module.store.api.table.TableRuntimeApi.class)); }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    private void login(Integer userType, Long shopId) {
        var user = new LoginUser().setId(3L).setUserType(userType).setShopId(shopId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", AuthorityUtils.NO_AUTHORITIES));
    }

    @Test void anonymousAndMemberCannotReadStaffOrderOrTable() {
        assertThrows(ServiceException.class, () -> access.requireOrder(10L));
        login(UserTypeEnum.MEMBER.getValue(), 1L);
        assertThrows(ServiceException.class, () -> access.requireTable(5L));
        verifyNoInteractions(orders, tables);
    }

    @Test void staffCannotAccessAnotherShopsOrderOrTable() {
        login(UserTypeEnum.ADMIN.getValue(), 1L);
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).dineType(1).tableId(5L).shopId(2L).build());
        when(tables.getShopId(5L)).thenReturn(2L);
        assertEquals(403, assertThrows(ServiceException.class, () -> access.requireOrder(10L)).getCode());
        assertEquals(403, assertThrows(ServiceException.class, () -> access.requireTable(5L)).getCode());
    }

    @Test void sameShopOtherEmployeesOrderIsDeniedUnlessExplicitlyGrantedAll() {
        login(UserTypeEnum.ADMIN.getValue(), 1L);
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).dineType(1).tableId(5L).shopId(1L).serverId(4L).build());
        assertThrows(ServiceException.class, () -> access.requireOrder(10L));
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query-all")).thenReturn(true);
        assertDoesNotThrow(() -> access.requireOrder(10L));
    }

    @Test void createOnlyCannotUseAddEndpointOrOccupiedTableAsSubmit() {
        login(UserTypeEnum.ADMIN.getValue(), 1L);
        when(tables.getShopId(5L)).thenReturn(1L);
        assertThrows(ServiceException.class, () -> access.requireSubmission(5L, true));
        when(orders.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(java.util.List.of(StoreOrderDO.builder().id(10L).build()));
        assertThrows(ServiceException.class, () -> access.requireSubmission(5L, false));
    }

    @Test void sameShopResourcesAreAllowedButNonDineOrdersAreRejected() {
        login(UserTypeEnum.ADMIN.getValue(), 1L);
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).dineType(1).tableId(5L).shopId(1L).serverId(3L).build());
        when(tables.getShopId(5L)).thenReturn(1L);
        access.requireOrder(10L); access.requireTable(5L);
        when(orders.selectById(11L)).thenReturn(StoreOrderDO.builder().id(11L).dineType(0).shopId(1L).serverId(3L).build());
        assertThrows(ServiceException.class, () -> access.requireOrder(11L));
    }
}
