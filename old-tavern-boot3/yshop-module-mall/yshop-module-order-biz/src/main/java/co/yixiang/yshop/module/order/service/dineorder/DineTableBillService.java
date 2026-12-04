package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.TABLE_SESSION_INVALID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DineTableBillService implements TableBillApi {
    private final TableBillContextApi tables;
    private final TableRuntimeApi runtime;
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final ObjectMapper json;

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Bill getForGuest(Long tableId, String token) {
        // 与清台共用桌台锁，校验令牌到读完账单期间不能重开桌台。
        runtime.lockTableGroup(tableId);
        runtime.validateAccess(tableId, token);
        return getCurrentBill(tableId);
    }

    @Override
    public Bill getCurrentBill(Long tableId) {
        return build(tables.current(tableId));
    }

    @Override
    public Bill getBillForToken(Long tableId, String token) {
        // 历史只读资格必须绑定原营业会话，不得用同一桌号解析到新客账单。
        var context = tables.billContextByToken(tableId, token);
        if (context == null || context.sessionId() == null)
            throw exception(TABLE_SESSION_INVALID);
        return build(context);
    }

    private Bill build(TableBillContextApi.Context context) {
        List<StoreOrderDO> batch = context.sessionId() == null ? List.of() : orders.selectList(
                new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getTableId, context.tableId())
                        .eq(StoreOrderDO::getShopId, context.shopId())
                        .eq(StoreOrderDO::getTableSessionId, context.sessionId())
                        .eq(StoreOrderDO::getDineType, 1)
                        .in(StoreOrderDO::getOrderState, List.of(10, 20, 30, 40, 50, 60, 70))
                        .orderByAsc(StoreOrderDO::getId));
        Map<Long, List<StoreOrderCartInfoDO>> lines = batch.isEmpty() ? Map.of() : items.selectList(
                new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                        .in(StoreOrderCartInfoDO::getOid, batch.stream().map(StoreOrderDO::getId).toList())
                        .gt(StoreOrderCartInfoDO::getNumber, 0).orderByAsc(StoreOrderCartInfoDO::getId))
                .stream().collect(Collectors.groupingBy(StoreOrderCartInfoDO::getOid));
        var result = batch.stream().map(order -> project(order, lines.getOrDefault(order.getId(), List.of()))).toList();
        BigDecimal original = BigDecimal.ZERO, discount = BigDecimal.ZERO, paid = BigDecimal.ZERO,
                unpaid = BigDecimal.ZERO, pending = BigDecimal.ZERO;
        int quantity = 0;
        for (var order : result) {
            original = original.add(order.originalAmount());
            discount = discount.add(order.discountAmount());
            if (order.paid()) paid = paid.add(order.payableAmount());
            else unpaid = unpaid.add(order.payableAmount());
            if (order.onlinePending()) pending = pending.add(order.payableAmount());
            quantity += order.items().stream().mapToInt(Item::number).sum();
        }
        return new Bill(context.tableId(), context.tableCode(), result, quantity, money(original), money(discount),
                money(paid), money(unpaid), money(pending));
    }

    private Order project(StoreOrderDO order, List<StoreOrderCartInfoDO> details) {
        boolean paid = Integer.valueOf(1).equals(order.getPaid());
        boolean pending = !paid && order.getPayType() != null && order.getPayType().startsWith("online_pending_");
        BigDecimal payable = (paid || pending) && order.getPayableAmount() != null
                ? order.getPayableAmount() : paid ? order.getPayPrice() : DinePayableAmount.of(order);
        payable = money(payable);
        BigDecimal original = money(order.getTotalPrice());
        return new Order(order.getOrderId(), order.getOrderState(), paid, pending, order.getCreateTime(),
                mask(order.getMark()), original, money(original.subtract(payable)), payable,
                details.stream().map(i -> new Item(i.getId(), i.getTitle(), i.getSpec(), i.getNumber(),
                        money(i.getPrice()), money(money(i.getPrice()).multiply(BigDecimal.valueOf(i.getNumber()))),
                        i.getImage(), remark(i.getCartInfo()))).toList());
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private static String mask(String value) { return value == null ? "" : value.replaceAll("\\d{7,}", "***"); }

    private String remark(String value) {
        if (value == null || value.isBlank()) return "";
        String text = value.trim();
        if (text.startsWith("[")) return "";
        if (text.startsWith("{")) {
            try {
                var node = json.readTree(text);
                return mask(node.path("remark").asText(node.path("mark").asText("")));
            } catch (Exception ignored) { return ""; }
        }
        return mask(text);
    }
}
