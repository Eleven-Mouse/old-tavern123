package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** 桌台总览聚合：单请求组装权限位、账单、进度、赠饮与结账信息，权限位决定敏感内容是否随总览下发。 */
class StaffDineTableOverviewServiceTest {
    private final StaffDineOrderAccessService access = mock(StaffDineOrderAccessService.class);
    private final co.yixiang.yshop.module.order.service.dineorder.DineOrderService dineOrders =
            mock(co.yixiang.yshop.module.order.service.dineorder.DineOrderService.class);
    private final DineProductionService production = mock(DineProductionService.class);
    private final DineGiftRequestService giftRequests = mock(DineGiftRequestService.class);
    private final OfflinePaymentCodeQueryService paymentCodes = mock(OfflinePaymentCodeQueryService.class);
    private final TableBillV2Api tableBills = mock(TableBillV2Api.class);
    private final StaffTableBillScope billScope = mock(StaffTableBillScope.class);
    private final co.yixiang.yshop.module.system.api.permission.PermissionApi permissionApi =
            mock(co.yixiang.yshop.module.system.api.permission.PermissionApi.class);

    private StaffDineTableOverviewService service(Set<String> granted) {
        var user = new LoginUser().setId(3L).setUserType(UserTypeEnum.ADMIN.getValue()).setShopId(1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", AuthorityUtils.NO_AUTHORITIES));
        when(permissionApi.hasAnyPermissions(anyLong(), any(String[].class))).thenAnswer(inv -> {
            // Mockito 会展开 varargs：单权限调用时第二个参数是 String，多权限时是 String[]
            Object arg = inv.getArgument(1);
            java.util.List<String> perms = arg instanceof String[]
                    ? java.util.Arrays.asList((String[]) arg) : java.util.List.of((String) arg);
            return perms.size() == 1 && granted.contains(perms.get(0));
        });
        var result = new StaffDineTableOverviewService(access, dineOrders, production, giftRequests,
                paymentCodes, tableBills, billScope, new com.fasterxml.jackson.databind.ObjectMapper());
        ReflectionTestUtils.setField(result, "permissionApi", permissionApi);
        return result;
    }

    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    private Map<String, Object> snapshot(long orderId, int state, boolean tablePending) {
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("orderId", orderId);
        order.put("orderState", state);
        order.put("onlinePaymentPending", false);
        order.put("tableSettlementPending", tablePending);
        order.put("stateVersion", 7L);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("itemId", 77L);
        item.put("title", "长岛冰茶");
        item.put("number", 2);
        order.put("items", List.of(item));
        return order;
    }

    private void stubTable() {
        when(access.visibleActiveOrders(5L)).thenReturn(List.of(100L, 101L));
        when(dineOrders.getStaffSnapshot(100L)).thenReturn(snapshot(100L, 60, false));
        when(dineOrders.getStaffSnapshot(101L)).thenReturn(snapshot(101L, 20, true));
        when(production.progress(100L)).thenReturn(List.of(Map.of("itemId", 77L, "ready", 1)));
        when(giftRequests.list(100L)).thenReturn(List.of(Map.of("id", 9L, "status", "PENDING")));
        when(billScope.filter(any(TableBillV2Api.Bill.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void aggregatesPermissionsBillProgressGiftAndCheckoutInOneResponse() {
        stubTable();
        var bill = new TableBillApi.Bill(5L, "A01", List.of(), 2, BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO);
        when(tableBills.getCurrentBill(5L)).thenReturn(new TableBillV2Api.Bill(bill, List.of()));
        when(dineOrders.settlementPreview(100L)).thenReturn(Map.of("payableAmount", BigDecimal.TEN));
        when(paymentCodes.getForOrder(anyLong())).thenReturn("https://code");
        when(dineOrders.tableSettlementPreview(5L)).thenReturn(Map.of("settleable", true, "orders", List.of()));

        var overview = service(Set.of("order:dine-order:query", "order:dine-order:settle",
                "order:dine-order:gift-approve", "order:dine-order:query-all")).overview(5L);

        assertEquals(Boolean.TRUE, ((Map<?, ?>) overview.get("permissions")).get("settle"));
        assertEquals(2, ((Map<?, ?>) overview.get("bill")).get("quantity"));
        var orders = (List<Map<String, Object>>) overview.get("orders");
        assertEquals(2, orders.size());
        assertEquals(1, ((Map<?, ?>) ((Map<?, ?>) ((List<?>) orders.get(0).get("items")).get(0)).get("production")).get("ready"));
        assertEquals(1, ((List<?>) orders.get(0).get("giftRequests")).size());
        assertEquals(BigDecimal.TEN, ((Map<?, ?>) orders.get(0).get("preview")).get("payableAmount"));
        assertEquals("https://code", orders.get(0).get("paymentCode"));
        assertNull(orders.get(1).get("preview"));
        assertNotNull(overview.get("tablePayment"));
    }

    @Test
    void withoutSettlePermissionNoCheckoutDataAndWithoutGiftPermissionNoGiftList() {
        stubTable();
        when(tableBills.getCurrentBill(5L)).thenThrow(new RuntimeException("no session"));

        var overview = service(Set.of("order:dine-order:query")).overview(5L);

        assertNull(overview.get("bill"));
        assertNull(overview.get("tablePayment"));
        var orders = (List<Map<String, Object>>) overview.get("orders");
        assertTrue(((List<?>) orders.get(0).get("giftRequests")).isEmpty());
        verify(dineOrders, never()).settlementPreview(anyLong());
        verify(dineOrders, never()).tableSettlementPreview(anyLong());
        verifyNoInteractions(paymentCodes);
    }

    @Test
    void tablePaymentHiddenWhenTablePreviewNotSettleable() {
        stubTable();
        when(tableBills.getCurrentBill(5L)).thenThrow(new RuntimeException("no session"));
        when(dineOrders.settlementPreview(100L)).thenReturn(Map.of("payableAmount", BigDecimal.TEN));
        when(paymentCodes.getForOrder(anyLong())).thenReturn("https://code");
        when(dineOrders.tableSettlementPreview(5L)).thenReturn(Map.of("settleable", false));

        var overview = service(Set.of("order:dine-order:query", "order:dine-order:settle",
                "order:dine-order:query-all")).overview(5L);

        // 逐笔预览正常下发（订单 100 可结账），但整桌预览不可结时不下发整桌收款信息
        assertNotNull(orders(overview).get(0).get("preview"));
        assertNull(overview.get("tablePayment"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> orders(Map<String, Object> overview) {
        return (List<Map<String, Object>>) overview.get("orders");
    }
}
