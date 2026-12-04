package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 服务员端桌台总览聚合：一次请求返回权限位、整桌账单、订单快照（含出品进度、赠饮申请、结账预览）和整桌结账信息。
 * 只做只读聚合与组装，业务规则仍由各原有服务承担；替代服务员端一次刷新十几个请求的 N+1 拉取。
 */
@Service
@RequiredArgsConstructor
public class StaffDineTableOverviewService {
    private final StaffDineOrderAccessService access;
    private final DineOrderService dineOrders;
    private final DineProductionService production;
    private final DineGiftRequestService giftRequests;
    private final OfflinePaymentCodeQueryService paymentCodes;
    private final TableBillV2Api tableBills;
    private final StaffTableBillScope billScope;
    private final ObjectMapper objectMapper;
    @Resource
    private co.yixiang.yshop.module.system.api.permission.PermissionApi permissionApi;

    public Map<String, Object> overview(Long tableId) {
        access.requireTable(tableId);
        Long staffId = SecurityFrameworkUtils.getLoginUserId();
        Map<String, Boolean> permissions = buildPermissions(staffId);
        boolean settle = Boolean.TRUE.equals(permissions.get("settle"));
        boolean giftVisible = Boolean.TRUE.equals(permissions.get("giftRequest"))
                || Boolean.TRUE.equals(permissions.get("giftApprove"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("permissions", permissions);
        result.put("bill", currentBill(tableId));

        List<Map<String, Object>> orders = new ArrayList<>();
        Long pendingTableOrderId = null;
        for (Long orderId : access.visibleActiveOrders(tableId)) {
            Map<String, Object> order = new LinkedHashMap<>(dineOrders.getStaffSnapshot(orderId));
            order.put("giftRequests", giftVisible ? giftRequests.list(orderId) : List.of());
            order.put("items", mergeProduction(order.get("items"), production.progress(orderId)));
            boolean onlinePending = Boolean.TRUE.equals(order.get("onlinePaymentPending"));
            boolean tablePending = Boolean.TRUE.equals(order.get("tableSettlementPending"));
            if (settle && Integer.valueOf(60).equals(order.get("orderState")) && !onlinePending && !tablePending) {
                order.put("preview", dineOrders.settlementPreview(orderId));
                order.put("paymentCode", paymentCodes.getForOrder(orderId));
                order.put("codeFailed", false);
            }
            if (tablePending && !onlinePending && pendingTableOrderId == null) pendingTableOrderId = orderId;
            orders.add(order);
        }
        result.put("orders", orders);
        result.put("tablePayment", buildTablePayment(settle, tableId, pendingTableOrderId));
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> mergeProduction(Object items, List<Map<String, Object>> progress) {
        List<Map<String, Object>> source = items instanceof List ? (List<Map<String, Object>>) items : List.of();
        List<Map<String, Object>> merged = new ArrayList<>();
        for (Map<String, Object> item : source) {
            Map<String, Object> row = new LinkedHashMap<>(item);
            progress.stream().filter(p -> Objects.equals(p.get("itemId"), item.get("itemId"))).findFirst()
                    .ifPresent(p -> row.put("production", p));
            merged.add(row);
        }
        return merged;
    }

    private Map<String, Object> buildTablePayment(boolean settle, Long tableId, Long pendingTableOrderId) {
        if (!settle || pendingTableOrderId == null) return null;
        try {
            Map<String, Object> preview = dineOrders.tableSettlementPreview(tableId);
            if (!Boolean.TRUE.equals(preview.get("settleable"))) return null;
            Map<String, Object> payment = new LinkedHashMap<>();
            payment.put("preview", preview);
            payment.put("code", paymentCodes.getForOrder(pendingTableOrderId));
            payment.put("codeFailed", false);
            return payment;
        } catch (Exception ex) {
            // 整桌预览暂不可用时不阻断总览刷新，服务端结账校验仍在确认接口兜底
            return null;
        }
    }

    /** 账单暂不可用（如清台后无活跃会话）返回 null，由前端提示并可单独重试，不阻断订单数据刷新。 */
    private Map<String, Object> currentBill(Long tableId) {
        try {
            TableBillV2Api.Bill bill = billScope.filter(tableBills.getCurrentBill(tableId));
            if (bill == null || bill.bill() == null) return null;
            Map<String, Object> data = objectMapper.convertValue(bill.bill(), new TypeReference<Map<String, Object>>() {});
            data.put("batches", bill.batches());
            return data;
        } catch (Exception ex) {
            return null;
        }
    }

    /** 与 StaffDineOrderController#permissions 保持同一权限位集合。 */
    private Map<String, Boolean> buildPermissions(Long staffId) {
        Map<String, Boolean> result = new LinkedHashMap<>();
        result.put("advance", has(staffId, "order:dine-order:operate") || has(staffId, "order:dine-order:serve"));
        result.put("addItems", has(staffId, "order:dine-order:add-items"));
        result.put("edit", has(staffId, "order:dine-order:edit"));
        result.put("tableOp", has(staffId, "order:dine-order:table-op"));
        result.put("giftRequest", has(staffId, "order:dine-order:gift-request"));
        result.put("giftApprove", has(staffId, "order:dine-order:gift-approve"));
        result.put("refund", has(staffId, "order:dine-order:refund"));
        result.put("create", has(staffId, "order:dine-order:create"));
        result.put("operate", has(staffId, "order:dine-order:operate"));
        result.put("settle", has(staffId, "order:dine-order:settle"));
        result.put("production", has(staffId, "order:dine-order:production"));
        result.put("viewAll", access.canReadAll());
        return result;
    }

    private boolean has(Long staffId, String permission) {
        return permissionApi.hasAnyPermissions(staffId, permission);
    }
}
