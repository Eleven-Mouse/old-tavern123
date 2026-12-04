package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffOfflineOrderServiceTest {
    final StaffOfflineRequestMapper requests = mock(StaffOfflineRequestMapper.class);
    final StaffOfflineRegistry registry = mock(StaffOfflineRegistry.class);
    final AppTableService sessions = mock(AppTableService.class);
    final TableRuntimeApi tables = mock(TableRuntimeApi.class);
    final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    final StoreOrderCartInfoMapper items = mock(StoreOrderCartInfoMapper.class);
    final AppStoreOrderService ordering = mock(AppStoreOrderService.class);
    final MemberUserApi members = mock(MemberUserApi.class);
    final co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi stock = mock(co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi.class);
    StaffOfflineOrderService service;
    StaffOfflineOrderService.Submission req;
    StaffOfflineRequestMapper.Entry entry;
    StoreOrderDO stored;
    @BeforeEach void setup() {
        service = new StaffOfflineOrderService(requests, registry, sessions, tables, orders, items, ordering, members, stock, new ObjectMapper());
        req = new StaffOfflineOrderService.Submission();
        req.setStaffId(1L); req.setMemberId(0L); req.setRequestId("original-request-1234");
        req.setSessionToken("original-session"); req.setExpectedTotal(new BigDecimal("20.00")); req.setExpectedPrices(List.of(new BigDecimal("20.00")));
        var order = new AppOrderParam(); order.setTableId(5L); order.setShopId("1"); order.setProductId(List.of("9"));
        order.setSpec(List.of("标准")); order.setNumber(List.of("1")); req.setOrder(order);
        entry = new StaffOfflineRequestMapper.Entry(); entry.setStaffId(1L); entry.setStatus("RESERVED");
        when(requests.lock(anyString())).thenReturn(entry);
        // 并桌改造后 submit 会解析主桌：普通桌返回自身（真实实现语义）；Mockito 对未打桩 Long 默认返回 0，会导致归属校验误判
        when(tables.resolvePrimaryTableId(anyLong())).thenAnswer(inv -> inv.getArgument(0));
        when(ordering.createDineOrder(eq(0L), any())).thenReturn(Map.of("orderId", "original-order"));
        stored = StoreOrderDO.builder().id(10L).orderId("original-order").tableId(5L).uid(0L).totalPrice(new BigDecimal("20.00")).build();
        when(orders.selectOne(any(Wrapper.class))).thenReturn(stored);
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(StoreOrderCartInfoDO.builder().price(new BigDecimal("20.00")).build()));
    }
    @Test void deliveryBindsOriginalActorSessionAndResultWithoutMutatingPayload() {
        assertEquals("DELIVERED", service.submit(1L, req).get("status"));
        verify(tables).validateAccess(5L, "original-session");
        verify(ordering).createDineOrder(eq(0L), argThat(p -> p.getTableSessionToken().equals("original-session") && p.getRequestId().startsWith("sf-")));
        verify(requests).delivered(anyString(), anyString(), eq("original-order"));
        assertNull(req.getOrder().getRequestId()); assertNull(req.getOrder().getTableSessionToken());
    }
    @Test void lostResponseReturnsOriginalResultWithoutRevalidatingOrCreating() {
        entry.setStatus("DELIVERED"); entry.setOrderNo("original-order");
        assertEquals("original-order", service.submit(1L, req).get("orderId"));
        verifyNoInteractions(tables, orders, ordering, members);
    }
    @Test void otherEmployeeIsRejectedBeforeAnyBusinessCall() {
        assertThrows(ServiceException.class, () -> service.submit(2L, req));
        verifyNoInteractions(requests, registry, ordering);
    }
    @Test void cancelledTombstoneRejectsLateOriginalRequest() {
        entry.setStatus("CANCELLED"); assertThrows(ServiceException.class, () -> service.submit(1L, req)); verifyNoInteractions(ordering);
    }
    @Test void changedFingerprintDoesNotReuseExistingOrder() {
        entry.setDigest("different"); assertThrows(ServiceException.class, () -> service.submit(1L, req)); verifyNoInteractions(ordering);
    }
    @Test void clearedTableOrExpiredOriginalSessionStopsBeforeOrdering() {
        doThrow(new ServiceException(409, "会话已失效")).when(tables).validateAccess(5L, "original-session");
        assertThrows(ServiceException.class, () -> service.submit(1L, req)); verifyNoInteractions(ordering);
    }
    @Test void originalMemberMustStillExist() {
        req.setMemberId(7L); when(members.getUser(7L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.submit(1L, req)); verifyNoInteractions(ordering);
    }
    @Test void addItemsRejectsSettledOrChangedMemberTarget() {
        req.setTargetOrderId(10L); stored.setPaid(1); stored.setOrderState(70);
        assertThrows(ServiceException.class, () -> service.submit(1L, req)); verifyNoInteractions(ordering);
    }
    @Test void inventoryFailureNeverRecordsDelivered() {
        when(ordering.createDineOrder(anyLong(), any())).thenThrow(new ServiceException(409, "库存不足"));
        assertThrows(ServiceException.class, () -> service.submit(1L, req)); verify(requests, never()).delivered(any(), any(), any());
    }
    @Test void priceChangesNeverRecordDelivered() {
        stored.setTotalPrice(new BigDecimal("21.00")); assertThrows(ServiceException.class, () -> service.submit(1L, req));
        verify(requests, never()).delivered(any(), any(), any());
    }
    @Test void individualSkuPriceChangesAreRejectedEvenIfTotalMatches() {
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(StoreOrderCartInfoDO.builder().price(new BigDecimal("19.00")).build()));
        assertThrows(ServiceException.class, () -> service.submit(1L, req)); verify(requests, never()).delivered(any(), any(), any());
    }
    @Test void cancellationReportsDeliveredInsteadOfDiscardingUnknownOrder() {
        entry.setStatus("DELIVERED"); entry.setOrderNo("original-order");
        assertEquals("DELIVERED", service.status(1L, req.getRequestId(), true).get("status"));
        verify(requests, never()).cancel(anyString());
    }
}
