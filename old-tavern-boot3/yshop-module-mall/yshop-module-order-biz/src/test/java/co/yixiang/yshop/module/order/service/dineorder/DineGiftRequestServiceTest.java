package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineGiftRequestServiceTest {
    final StoreOrderStatusMapper logs = mock(StoreOrderStatusMapper.class);
    final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    final StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
    final TableRuntimeApi tables = mock(TableRuntimeApi.class);
    final StaffDineOrderAccessService access = mock(StaffDineOrderAccessService.class);
    final DineProductionService production = mock(DineProductionService.class);
    final DineGiftRequestService service = new DineGiftRequestService(logs, orders, items, tables, access, production);
    StoreOrderDO order;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(3L).setUserType(2), "", AuthorityUtils.NO_AUTHORITIES));
        order = StoreOrderDO.builder().id(10L).tableId(5L).shopId(1L).dineType(1).orderState(20).paid(0).build();
        when(orders.selectById(10L)).thenReturn(order);
        when(orders.selectOne(any(Wrapper.class))).thenReturn(order);
        when(items.selectById(100L)).thenReturn(StoreOrderCartInfoDO.builder().id(100L).oid(10L).number(1).build());
        when(logs.selectList(any(Wrapper.class))).thenReturn(List.of());
        doAnswer(call -> { ((StoreOrderStatusDO) call.getArgument(0)).setId(50L); return 1; }).when(logs).insert(any(StoreOrderStatusDO.class));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private DineGiftRequestService.Request request() {
        var req = new DineGiftRequestService.Request(); req.setItemId(100L); req.setReason("顾客生日"); req.setRequestId("gift-request-123"); return req;
    }
    private StoreOrderStatusDO storedRequest() {
        return StoreOrderStatusDO.builder().id(50L).oid(10L).operatorId(3L).reason("顾客生日").changeType("GIFT_REQUEST")
                .changeMessage(JsonUtils.toJsonString(Map.of("itemId",100L,"requestId","gift-request-123"))).build();
    }

    @Test void requestOnlyAppendsAuditAndDoesNotApplyGiftOrChangeAmount() {
        assertEquals(50L, service.request(10L, request()));
        verifyNoInteractions(production);
        verify(orders, never()).updateById(any(StoreOrderDO.class));
        verify(items, never()).insert(any(StoreOrderCartInfoDO.class));
        verify(tables).lockTables(List.of(5L));
    }
    @Test void sameRequestReplaysButChangedReasonIsRejected() {
        when(logs.selectList(any(Wrapper.class))).thenReturn(List.of(storedRequest()));
        assertEquals(50L, service.request(10L, request()));
        var changed = request(); changed.setReason("不同申请");
        assertThrows(ServiceException.class, () -> service.request(10L, changed));
        verify(logs, never()).insert(any(StoreOrderStatusDO.class));
    }
    @Test void approvalAppliesGiftThroughExistingTransactionalProductionService() {
        when(logs.selectById(50L)).thenReturn(storedRequest());
        var review = new DineGiftRequestService.Review(); review.setApproved(true); review.setReason("已核实生日");
        service.review(10L, 50L, review);
        verify(production).operate(eq(10L), eq(3L), argThat(op -> "GIFT".equals(op.getOp()) && "gift-approval-50".equals(op.getRequestId())));
        verify(logs).insert(argThat((StoreOrderStatusDO log) -> "GIFT_APPROVED".equals(log.getChangeType())));
    }
    @Test void rejectedOrPreviouslyApprovedRequestDoesNotApplyGiftAgain() {
        when(logs.selectById(50L)).thenReturn(storedRequest());
        var review = new DineGiftRequestService.Review(); review.setApproved(false); review.setReason("未满足条件");
        service.review(10L, 50L, review);
        verifyNoInteractions(production);
        when(logs.selectOne(any(Wrapper.class))).thenReturn(StoreOrderStatusDO.builder().changeType("GIFT_APPROVED").build());
        review.setApproved(true); service.review(10L,50L,review);
        review.setApproved(false); assertThrows(ServiceException.class, () -> service.review(10L,50L,review));
        verifyNoInteractions(production);
    }
    @Test void settledOrderCannotCreateGiftRequest() {
        order.setOrderState(70); order.setPaid(1);
        assertThrows(ServiceException.class, () -> service.request(10L,request()));
        verifyNoInteractions(production);
    }
}
