package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffMemberOrderReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffBindMemberReqVO;
import co.yixiang.yshop.module.member.api.benefit.MemberLevelBenefitApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffMemberOrderTest {
    private final StaffDineOrderService service = new StaffDineOrderService();
    private final MemberUserApi members = mock(MemberUserApi.class);
    private final AppStoreOrderService ordering = mock(AppStoreOrderService.class);
    private final AppTableService tables = mock(AppTableService.class);
    private final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    private final MemberLevelBenefitApi levels = mock(MemberLevelBenefitApi.class);
    private final MemberPromotionGiftApi gifts = mock(MemberPromotionGiftApi.class);
    private final TableRuntimeApi runtime = mock(TableRuntimeApi.class);
    private final DineOrderService dine = mock(DineOrderService.class);
    private final StoreOrderStatusService audit = mock(StoreOrderStatusService.class);

    @BeforeEach
    void setup() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderDO.class);
        ReflectionTestUtils.setField(service, "memberUserApi", members);
        ReflectionTestUtils.setField(service, "appStoreOrderService", ordering);
        ReflectionTestUtils.setField(service, "appTableService", tables);
        ReflectionTestUtils.setField(service, "storeOrderMapper", orders);
        ReflectionTestUtils.setField(service, "memberLevelBenefitApi", levels);
        ReflectionTestUtils.setField(service, "memberPromotionGiftApi", gifts);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
        ReflectionTestUtils.setField(service, "dineOrderService", dine);
        ReflectionTestUtils.setField(service, "orderStatusService", audit);
        when(tables.createStaffSession(5L)).thenReturn("session");
        when(ordering.createDineOrder(anyLong(), any())).thenReturn(Map.of("orderId", 10L));
        when(ordering.addItems(anyLong(), any())).thenReturn(Map.of("orderId", 10L));
        when(orders.selectById(10L)).thenReturn(StoreOrderDO.builder().id(10L).uid(7L).tableId(5L).build());
        when(orders.selectOne(any(Wrapper.class))).thenReturn(StoreOrderDO.builder().id(10L).uid(7L).tableId(5L).build());
    }

    @Test
    void businessOrderNumber_shouldResolveDatabasePrimaryKeyForStaffAssignment() {
        String orderNo = "1980000000000000001";
        when(ordering.createDineOrder(anyLong(), any())).thenReturn(Map.of("orderId", orderNo));
        when(orders.selectOne(any(Wrapper.class))).thenReturn(
                StoreOrderDO.builder().id(10L).orderId(orderNo).uid(0L).tableId(5L).build());
        AppOrderParam req = new AppOrderParam(); req.setTableId(5L); req.setRequestId("order-no-1");

        assertEquals(orderNo, service.submit(3L, req).get("orderId"));
        verify(orders).updateById(argThat(order -> Long.valueOf(10L).equals(order.getId())
                && Long.valueOf(3L).equals(order.getServerId())));
        verify(orders, never()).selectById(Long.valueOf(orderNo));
    }

    @Test
    void replayFromAnotherStaff_shouldNotOverwriteOriginalAssignment() {
        when(orders.selectOne(any(Wrapper.class))).thenReturn(
                StoreOrderDO.builder().id(10L).uid(0L).tableId(5L).serverId(4L).build());
        AppOrderParam req = new AppOrderParam(); req.setTableId(5L); req.setRequestId("other-staff");
        assertThrows(ServiceException.class, () -> service.submit(3L, req));
        verify(orders, never()).updateById(any(StoreOrderDO.class));
    }

    @Test
    void memberSubmitAndAdd_shouldUseMemberIdentityForExistingPricingAndBenefits() {
        MemberUserRespDTO member = new MemberUserRespDTO(); member.setId(7L); member.setStatus(0);
        when(members.getUser(7L)).thenReturn(member);
        StaffMemberOrderReqVO req = request();
        req.setMobile("13800000000"); req.setCouponId("123"); req.setPayType("balance");
        service.createWithMember(3L, req, false);
        assertNull(req.getMobile()); assertNull(req.getCouponId()); assertEquals("offline", req.getPayType());
        assertEquals("desk", req.getOrderType()); assertEquals("session", req.getTableSessionToken());
        verify(ordering).createDineOrder(7L, req);
        service.createWithMember(3L, req, true);
        verify(ordering).addItems(7L, req);
    }

    @Test
    void missingOrDisabledMember_shouldNeverCreateOrderOrConsumeBenefits() {
        assertThrows(ServiceException.class, () -> service.createWithMember(3L, request(), false));
        MemberUserRespDTO disabled = new MemberUserRespDTO(); disabled.setId(7L); disabled.setStatus(1);
        when(members.getUser(7L)).thenReturn(disabled);
        assertThrows(ServiceException.class, () -> service.createWithMember(3L, request(), false));
        verifyNoInteractions(ordering, tables, orders);
    }

    @Test
    void reusedRequestForOtherMember_shouldRejectAndNotChangeStaffAssignment() {
        MemberUserRespDTO member = new MemberUserRespDTO(); member.setId(7L); member.setStatus(0);
        when(members.getUser(7L)).thenReturn(member);
        when(orders.selectOne(any(Wrapper.class))).thenReturn(StoreOrderDO.builder().id(10L).uid(8L).tableId(5L).build());
        assertThrows(ServiceException.class, () -> service.createWithMember(3L, request(), false));
        verify(orders, never()).updateById(any(StoreOrderDO.class));
    }

    @Test
    void anonymousSubmit_shouldRemainAvailableWithoutMemberLookup() {
        when(orders.selectOne(any(Wrapper.class))).thenReturn(StoreOrderDO.builder().id(10L).uid(0L).tableId(5L).build());
        AppOrderParam req = new AppOrderParam(); req.setTableId(5L); req.setRequestId("anonymous-1");
        service.submit(3L, req);
        verify(ordering).createDineOrder(0L, req);
        verifyNoInteractions(members);
    }

    @Test
    void bindExistingOrder_shouldApplyDiscountThenConsumeOnlyRemainingPayableAndPublish() {
        StoreOrderDO order = bindableOrder();
        when(orders.selectById(10L)).thenReturn(order);
        when(orders.selectOne(any(Wrapper.class))).thenReturn(order);
        MemberUserRespDTO member = new MemberUserRespDTO(); member.setId(7L); member.setStatus(0);
        when(members.getUser(7L)).thenReturn(member);
        when(levels.getDiscount(7L)).thenReturn(new BigDecimal("0.90"));
        when(gifts.consumeForOrder(eq(7L), eq(10L), argThat(amount -> amount.compareTo(new BigDecimal("70.00")) == 0)))
                .thenReturn(new BigDecimal("30.00"));
        when(orders.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(dine.settlementPreview(10L)).thenReturn(Map.of("payableAmount", new BigDecimal("40.00")));
        assertEquals(new BigDecimal("40.00"), service.bindMember(10L, 3L, bindRequest()).get("payableAmount"));
        verify(runtime).lockTables(java.util.List.of(5L));
        verify(gifts).consumeForOrder(eq(7L), eq(10L), argThat(amount -> amount.compareTo(new BigDecimal("70.00")) == 0));
        verify(dine).publishOrderSync(10L);
    }

    @Test
    void bindingAgain_shouldNeverConsumeTwiceOrReplaceMember() {
        StoreOrderDO order = bindableOrder(); order.setUid(7L);
        when(orders.selectById(10L)).thenReturn(order);
        when(orders.selectOne(any(Wrapper.class))).thenReturn(order);
        service.bindMember(10L, 3L, bindRequest());
        verifyNoInteractions(gifts, levels, members);
        order.setUid(8L);
        assertThrows(ServiceException.class, () -> service.bindMember(10L, 3L, bindRequest()));
    }

    @Test
    void checkoutAndStaleVersion_shouldRejectBeforeAnyBenefitUse() {
        StoreOrderDO order = bindableOrder(); order.setOrderState(60);
        when(orders.selectById(10L)).thenReturn(order);
        when(orders.selectOne(any(Wrapper.class))).thenReturn(order);
        assertThrows(ServiceException.class, () -> service.bindMember(10L, 3L, bindRequest()));
        order.setOrderState(50); order.setStateVersion(2);
        assertThrows(ServiceException.class, () -> service.bindMember(10L, 3L, bindRequest()));
        verifyNoInteractions(gifts, levels, members);
    }

    private StoreOrderDO bindableOrder() {
        return StoreOrderDO.builder().id(10L).uid(0L).tableId(5L).dineType(1).paid(0).orderState(50)
                .stateVersion(1).totalPrice(new BigDecimal("100.00")).voucherAmount(new BigDecimal("20.00"))
                .giftAmount(BigDecimal.ZERO).build();
    }

    private StaffBindMemberReqVO bindRequest() {
        StaffBindMemberReqVO req = new StaffBindMemberReqVO();
        req.setMemberId(7L); req.setExpectedVersion(1); req.setRequestId("bind-1");
        return req;
    }

    private StaffMemberOrderReqVO request() {
        StaffMemberOrderReqVO req = new StaffMemberOrderReqVO();
        req.setMemberId(7L); req.setTableId(5L); req.setRequestId("member-1");
        return req;
    }
}
