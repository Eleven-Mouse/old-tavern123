package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO.View;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class StaffWorkbenchService {
    private static final BusinessDayRule BUSINESS_DAY = new BusinessDayRule("06:00");
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final StoreOrderMapper orders;
    private final StaffDineOrderAccessService access;
    private final DineOrderService dine;

    public Map<String, Object> summary() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("businessDate", BUSINESS_DAY.dateOf(now).toString());
        result.put("todayOrderCount", orders.selectCount(query(View.TODAY, now)));
        result.put("pendingOrderCount", orders.selectCount(query(View.PENDING, now)));
        result.put("settledOrderCount", orders.selectCount(query(View.SETTLED, now)));
        return result;
    }

    public PageResult<Order> page(StaffWorkbenchPageReqVO req) {
        var page = orders.selectPage(req, query(req.getView(), LocalDateTime.now(ZoneId.of("Asia/Shanghai")))
                .orderByDesc(StoreOrderDO::getCreateTime).orderByDesc(StoreOrderDO::getId));
        return new PageResult<>(page.getList().stream().map(this::project).toList(), page.getTotal());
    }

    public Map<String, Object> detail(Long id) {
        access.requireOrder(id);
        var order = orders.selectById(id);
        if (!SecurityFrameworkUtils.getLoginUserId().equals(order.getServerId())) {
            throw new ServiceException(403, "只能查看本人代客下单的订单");
        }
        Map<String, Object> result = new LinkedHashMap<>(dine.getStaffSnapshot(id));
        result.put("order", project(order));
        return result;
    }

    LambdaQueryWrapper<StoreOrderDO> query(View view, LocalDateTime now) {
        access.requireStaff();
        var user = SecurityFrameworkUtils.getLoginUser();
        var query = new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getServerId, user.getId()).eq(StoreOrderDO::getDineType, 1);
        if (user.getShopId() != null && user.getShopId() > 0) query.eq(StoreOrderDO::getShopId, user.getShopId());
        if (view == View.TODAY) {
            LocalDateTime start = BUSINESS_DAY.startsAt(BUSINESS_DAY.dateOf(now));
            query.ge(StoreOrderDO::getCreateTime, start).lt(StoreOrderDO::getCreateTime, start.plusDays(1));
        } else if (view == View.PENDING) {
            query.in(StoreOrderDO::getOrderState, 10, 20, 30, 40, 50, 60);
        } else if (view == View.SETTLED) {
            query.eq(StoreOrderDO::getOrderState, 70);
        } else {
            throw new ServiceException(400, "订单视图不能为空");
        }
        return query;
    }

    private Order project(StoreOrderDO order) {
        // 已付或线上支付中的订单优先读取锁定金额，避免历史账单随优惠口径改变。
        boolean locked = Integer.valueOf(1).equals(order.getPaid())
                || (order.getPayType() != null && order.getPayType().startsWith("online_pending_"));
        BigDecimal payable = locked && order.getPayableAmount() != null ? order.getPayableAmount()
                : Integer.valueOf(1).equals(order.getPaid()) ? order.getPayPrice() : DinePayableAmount.of(order);
        return new Order(order.getId(), order.getOrderId(), order.getTableId(), order.getTableCode(),
                order.getOrderState(), order.getCreateTime() == null ? null : order.getCreateTime().format(DISPLAY_TIME), payable);
    }

    public record Order(Long orderId, String orderNo, Long tableId, String tableCode, Integer orderState,
                        String createTime, BigDecimal payableAmount) { }
}
