package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 聚合金额和批次明细使用同一订单范围，防止从整桌合计推断他人消费。 */
@Service
@RequiredArgsConstructor
public class StaffTableBillScope {
    private final StaffDineOrderAccessService access;
    private final StoreOrderMapper orders;

    public TableBillApi.Bill filter(TableBillApi.Bill bill) {
        if (access.canReadAll()) return bill;
        List<String> numbers = bill.orders().stream().map(TableBillApi.Order::orderNo).toList();
        Set<String> own = numbers.isEmpty() ? Set.of() : orders.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .in(StoreOrderDO::getOrderId, numbers).eq(StoreOrderDO::getTableId, bill.tableId())
                .eq(StoreOrderDO::getServerId, SecurityFrameworkUtils.getLoginUserId()))
                .stream().map(StoreOrderDO::getOrderId).collect(Collectors.toSet());
        var visible = bill.orders().stream().filter(o -> own.contains(o.orderNo())).toList();
        BigDecimal original = BigDecimal.ZERO, discount = BigDecimal.ZERO, paid = BigDecimal.ZERO,
                unpaid = BigDecimal.ZERO, pending = BigDecimal.ZERO;
        int quantity = 0;
        for (var order : visible) {
            original = original.add(order.originalAmount()); discount = discount.add(order.discountAmount());
            quantity += order.items().stream().mapToInt(TableBillApi.Item::number).sum();
            if (order.paid()) paid = paid.add(order.payableAmount());
            else {
                unpaid = unpaid.add(order.payableAmount());
                if (order.onlinePending()) pending = pending.add(order.payableAmount());
            }
        }
        return new TableBillApi.Bill(bill.tableId(), bill.tableCode(), visible, quantity, original, discount, paid, unpaid, pending);
    }

    public TableBillV2Api.Bill filter(TableBillV2Api.Bill bill) {
        var scoped = filter(bill.bill());
        Set<String> numbers = scoped.orders().stream().map(TableBillApi.Order::orderNo).collect(Collectors.toSet());
        return new TableBillV2Api.Bill(scoped, bill.batches().stream().filter(b -> numbers.contains(b.orderNo())).toList());
    }
}
