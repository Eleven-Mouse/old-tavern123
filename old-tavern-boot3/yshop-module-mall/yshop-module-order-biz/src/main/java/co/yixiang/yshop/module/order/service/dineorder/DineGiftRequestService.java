package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderItemOpReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.production.DineProductionService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

/** 申请和决定均追加到订单审计流水，不修改原申请或提前发放赠饮。 */
@Service
@RequiredArgsConstructor
public class DineGiftRequestService {
    private final StoreOrderStatusMapper logs;
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final TableRuntimeApi tables;
    private final StaffDineOrderAccessService access;
    private final DineProductionService production;

    @Data public static class Request {
        @NotNull private Long itemId;
        /** 审计用途，可空；免确认流程下不再强制填写 */
        @Size(max = 200) private String reason;
        @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{8,64}") private String requestId;
    }
    @Data public static class Review {
        @NotNull private Boolean approved;
        /** 审计用途，可空；免确认流程下不再强制填写 */
        @Size(max = 200) private String reason;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long request(Long orderId, Request req) {
        var order = lock(orderId);
        String payload = JsonUtils.toJsonString(Map.of("itemId", req.getItemId(), "requestId", req.getRequestId()));
        for (var log : requests(orderId)) {
            Request existing = JsonUtils.parseObject(log.getChangeMessage(), Request.class);
            if (req.getRequestId().equals(existing.getRequestId())) {
                if (!Objects.equals(log.getOperatorId(), SecurityFrameworkUtils.getLoginUserId()) || (!payload.equals(log.getChangeMessage()) || !Objects.equals(req.getReason(), log.getReason()))) throw fail("申请编号已用于其他内容");
                return log.getId();
            }
        }
        requireOpen(order);
        var item = items.selectById(req.getItemId());
        if (item == null || !orderId.equals(item.getOid()) || item.getNumber() <= 0) throw fail("赠饮商品不存在");
        var log = audit(orderId, "GIFT_REQUEST", payload, req.getReason());
        return log.getId();
    }

    public List<Map<String, Object>> list(Long orderId) {
        access.requireOrder(orderId);
        return requests(orderId).stream().map(log -> {
            Request request = JsonUtils.parseObject(log.getChangeMessage(), Request.class);
            var decision = decision(orderId, log.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", log.getId()); row.put("itemId", request.getItemId()); row.put("reason", log.getReason());
            row.put("applicantId", log.getOperatorId()); row.put("status", decision == null ? "PENDING" : decision.getChangeType());
            row.put("reviewReason", decision == null ? null : decision.getReason());
            return row;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void review(Long orderId, Long requestId, Review review) {
        var order = lock(orderId);
        var request = logs.selectById(requestId);
        if (request == null || !orderId.equals(request.getOid()) || !"GIFT_REQUEST".equals(request.getChangeType())) throw fail("赠饮申请不存在");
        var previous = decision(orderId, requestId);
        String outcome = review.getApproved() ? "GIFT_APPROVED" : "GIFT_REJECTED";
        if (previous != null) {
            if (!outcome.equals(previous.getChangeType())) throw fail("申请已审核，不能变更决定");
            return;
        }
        requireOpen(order);
        if (review.getApproved()) {
            var original = JsonUtils.parseObject(request.getChangeMessage(), Request.class);
            var op = new DineOrderItemOpReqVO(); op.setItemId(original.getItemId()); op.setOp("GIFT");
            op.setReason(review.getReason()); op.setRequestId("gift-approval-" + requestId);
            production.operate(orderId, SecurityFrameworkUtils.getLoginUserId(), op);
        }
        audit(orderId, outcome, "gift-request-id=" + requestId, review.getReason());
    }

    private co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO lock(Long id) {
        access.requireOrder(id);
        var locator = orders.selectById(id);
        tables.lockTables(List.of(locator.getTableId()));
        var order = orders.selectOne(new LambdaQueryWrapper<co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO>()
                .eq(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getId, id).last("FOR UPDATE"));
        if (order == null || !Objects.equals(locator.getTableId(), order.getTableId())) throw fail("订单桌台已变化，请刷新");
        return order;
    }

    private void requireOpen(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO order) {
        if (order.getOrderState() == null || order.getOrderState() < 20 || order.getOrderState() >= 60 || Integer.valueOf(1).equals(order.getPaid()) || DineSettlementGuard.locked(order)) throw fail("当前订单状态不能申请或审核赠饮");
    }

    private List<StoreOrderStatusDO> requests(Long orderId) {
        return logs.selectList(new LambdaQueryWrapper<StoreOrderStatusDO>().eq(StoreOrderStatusDO::getOid, orderId)
                .eq(StoreOrderStatusDO::getChangeType, "GIFT_REQUEST").orderByAsc(StoreOrderStatusDO::getId));
    }
    private StoreOrderStatusDO decision(Long orderId, Long requestId) {
        return logs.selectOne(new LambdaQueryWrapper<StoreOrderStatusDO>().eq(StoreOrderStatusDO::getOid, orderId)
                .in(StoreOrderStatusDO::getChangeType, "GIFT_APPROVED", "GIFT_REJECTED")
                .eq(StoreOrderStatusDO::getChangeMessage, "gift-request-id=" + requestId));
    }
    private StoreOrderStatusDO audit(Long id, String type, String message, String reason) {
        var log = StoreOrderStatusDO.builder().oid(id).changeType(type).changeMessage(message).reason(reason)
                .operatorId(SecurityFrameworkUtils.getLoginUserId()).changeTime(LocalDateTime.now()).build();
        logs.insert(log); return log;
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}
