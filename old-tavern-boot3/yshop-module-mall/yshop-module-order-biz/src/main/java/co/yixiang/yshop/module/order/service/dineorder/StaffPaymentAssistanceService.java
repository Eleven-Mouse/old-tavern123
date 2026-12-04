package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.reminder.PaymentAssistanceReminderApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StaffPaymentAssistanceService {
    private final PaymentAssistanceReminderApi reminders;
    private final StoreOrderMapper orders;
    private final StaffDineOrderAccessService access;
    private final TableRuntimeApi runtime;

    public record Task(Long id, Long orderId, String orderNo, Long tableId, String tableCode,
                       LocalDateTime triggerTime, boolean claimed, boolean claimedByMe, BigDecimal payableAmount) {}

    @Transactional(readOnly = true)
    public List<Task> pending() {
        access.requireStaff();
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        var pending = reminders.pending(shopId);
        if (pending.isEmpty()) return List.of();
        var byId = orders.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(!access.canReadAll(), StoreOrderDO::getServerId, SecurityFrameworkUtils.getLoginUserId())
                .in(StoreOrderDO::getId, pending.stream().map(PaymentAssistanceReminderApi.Reminder::orderId).distinct().toList())
                .eq(shopId != null && shopId > 0, StoreOrderDO::getShopId, shopId))
                .stream().collect(Collectors.toMap(StoreOrderDO::getId, Function.identity()));
        Long me = SecurityFrameworkUtils.getLoginUserId();
        return pending.stream().filter(r -> actionable(byId.get(r.orderId()), r.shopId())).map(r -> {
            var order = byId.get(r.orderId());
            boolean claimed = Integer.valueOf(1).equals(r.status()) && r.handlerId() != null;
            return new Task(r.id(), order.getId(), order.getOrderId(), order.getTableId(), order.getTableCode(),
                    r.triggerTime(), claimed, claimed && Objects.equals(me, r.handlerId()), DinePayableAmount.of(order));
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long reminderId) {
        access.requireStaff();
        var reminder = reminders.find(reminderId);
        if (reminder == null) throw new ServiceException(404, "呼叫不存在");
        access.requireOrder(reminder.orderId());
        var located = orders.selectById(reminder.orderId());
        if (located == null || located.getTableId() == null) throw new ServiceException(409, "订单已变化，请刷新");
        runtime.lockTables(List.of(located.getTableId()));
        var order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, reminder.orderId()).last("FOR UPDATE"));
        if (!actionable(order, reminder.shopId()) || !Objects.equals(located.getTableId(), order.getTableId())) {
            throw new ServiceException(409, "订单已变化或无需线下接待，请刷新");
        }
        reminders.claim(reminder.id(), order.getShopId(), order.getId(), SecurityFrameworkUtils.getLoginUserId());
    }

    private boolean actionable(StoreOrderDO order, Long shopId) {
        return order != null && Integer.valueOf(1).equals(order.getDineType()) && order.getTableId() != null
                && Objects.equals(shopId, order.getShopId()) && Integer.valueOf(0).equals(order.getPaid())
                && Integer.valueOf(60).equals(order.getOrderState()) && "offline".equals(order.getPayType());
    }
}
