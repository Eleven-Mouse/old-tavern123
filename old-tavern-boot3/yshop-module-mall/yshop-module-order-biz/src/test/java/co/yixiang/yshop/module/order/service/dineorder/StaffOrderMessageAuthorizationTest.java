package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.websocket.core.util.WebSocketFrameworkUtils;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import co.yixiang.yshop.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffOrderMessageAuthorizationTest {
    final AdminUserApi users=mock(AdminUserApi.class);
    final PermissionApi permissions=mock(PermissionApi.class);
    final StoreOrderMapper orders=mock(StoreOrderMapper.class);
    final WebSocketSession session=mock(WebSocketSession.class);
    final StaffOrderMessageAuthorization authorization=new StaffOrderMessageAuthorization(users,permissions,orders);
    @BeforeEach void setup() {
        when(session.getAttributes()).thenReturn(Map.of(WebSocketFrameworkUtils.ATTRIBUTE_LOGIN_USER,new LoginUser().setId(3L).setUserType(2).setShopId(1L)));
        when(users.getUser(3L)).thenReturn(new AdminUserRespDTO().setId(3L).setStatus(0));
        when(permissions.hasAnyPermissions(3L,"order:dine-order:query")).thenReturn(true);
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).shopId(1L).serverId(4L).build());
    }
    @Test void sameShopBroadcastStillRequiresOwnershipOrAllPermission() {
        assertFalse(authorization.canReceive(session,"order-sync","{\"orderId\":10}"));
        when(permissions.hasAnyPermissions(3L,"order:dine-order:query-all")).thenReturn(true);
        assertTrue(authorization.canReceive(session,"order-sync","{\"orderId\":10}"));
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).shopId(2L).serverId(3L).build());
        assertFalse(authorization.canReceive(session,"order-sync","{\"orderId\":10}"));
    }
    @Test void removedQueryPermissionAlsoStopsExistingSocket() {
        when(permissions.hasAnyPermissions(3L,"order:dine-order:query")).thenReturn(false);
        assertFalse(authorization.canReceive(session,"operation-alert","{\"orderId\":10}"));
        verifyNoInteractions(orders);
    }
    @Test void disabledAccountIsDisconnectedBeforeAnyMessage() throws Exception {
        when(users.getUser(3L)).thenReturn(new AdminUserRespDTO().setId(3L).setStatus(1));
        assertFalse(authorization.canReceive(session,"order-sync","{\"orderId\":10}"));
        verify(session).close(CloseStatus.POLICY_VIOLATION); verifyNoInteractions(orders,permissions);
    }
}
