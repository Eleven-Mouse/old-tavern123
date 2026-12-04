package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.dineorder.*;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/staff/dine-order/v2")
@RequiredArgsConstructor
public class StaffDineBatchController {
    private final DineBatchService batches;
    private final TableBillV2Api bills;
    private final StaffDineOrderAccessService access;
    private final AppTableService sessions;
    private final StoreOrderMapper orders;
    private final co.yixiang.yshop.module.store.api.table.TableRuntimeApi tables;

    @jakarta.annotation.Resource private StaffTableBillScope scope;
    @jakarta.annotation.Resource private DineBatchRequestService batchRequests;

    @GetMapping("/table/{tableId}/bill")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<TableBillV2Api.Bill> bill(@PathVariable Long tableId) {
        access.requireTable(tableId); return success(scope.filter(bills.getCurrentBill(tableId)));
    }

    @PostMapping("/submit") @Transactional
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
    public CommonResult<Map<String, Object>> submit(@Valid @RequestBody AppOrderParam req) { return create(req, 0L); }

    @PostMapping("/submit-with-member") @Transactional
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
    public CommonResult<Map<String, Object>> member(@Valid @RequestBody StaffMemberOrderReqVO req) { return create(req, req.getMemberId()); }

    @PostMapping("/add-items") @Transactional
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:add-items')")
    public CommonResult<Map<String, Object>> add(@Valid @RequestBody AppOrderParam req) { return create(req, 0L, true); }

    @PostMapping("/add-items-with-member") @Transactional
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:add-items')")
    public CommonResult<Map<String, Object>> addMember(@Valid @RequestBody StaffMemberOrderReqVO req) { return create(req, req.getMemberId(), true); }

    private CommonResult<Map<String, Object>> create(AppOrderParam req, Long member) { return create(req, member, false); }
    private CommonResult<Map<String, Object>> create(AppOrderParam req, Long member, boolean add) {
        access.requireSubmission(req.getTableId(), add); req.setOrderType("desk"); req.setCouponId(null); req.setPayType("offline"); req.setMobile(null);
        tables.lockTableGroup(req.getTableId());
        req.setTableSessionToken(sessions.createStaffSession(req.getTableId()));
        Long target = null;
        if (add) {
            Long primaryTableId = tables.resolvePrimaryTableId(req.getTableId());
            if (primaryTableId == null) primaryTableId = req.getTableId();
            var active = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO>()
                    .eq(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getTableId, primaryTableId)
                    .eq(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getDineModel, 2)
                    .between(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getOrderState, 10, 60));
            if (active == null) throw new ServiceException(409, "原订单已结账或不存在，不能将加单转为新消费");
            target = active.getId();
        }
        return success(batches.submit(member, getLoginUserId(), "staff", req, target));
    }

    @PostMapping("/{orderId}/batch/{batchId}/bind-member")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Map<String, Object>> bind(@PathVariable Long orderId, @PathVariable Long batchId, @Valid @RequestBody StaffBindMemberReqVO req) {
        access.requireOrder(orderId);
        return success(batches.bindMember(orderId, batchId, req.getMemberId(), req.getExpectedVersion(), getLoginUserId()));
    }

    @PostMapping("/{orderId}/batch/{batchId}/state-idempotent")
    @PreAuthorize("isAuthenticated() and ((#req.targetState == 20 and @ss.hasPermission('order:dine-order:production')) or (#req.targetState != 20 and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:serve') and #req.targetState == 50))))")
    public CommonResult<Boolean> stateIdempotent(@PathVariable Long orderId, @PathVariable Long batchId, @Valid @RequestBody DineOrderStateReqVO req) {
        access.requireOrder(orderId);
        batchRequests.advance(orderId, batchId, getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/{orderId}/batch/{batchId}/state")
    @PreAuthorize("isAuthenticated() and ((#req.targetState == 20 and @ss.hasPermission('order:dine-order:production')) or (#req.targetState != 20 and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:serve') and #req.targetState == 50))))")
    public CommonResult<Boolean> state(@PathVariable Long orderId, @PathVariable Long batchId, @Valid @RequestBody DineOrderStateReqVO req) {
        access.requireOrder(orderId);
        if (!List.of(20, 50, -10).contains(req.getTargetState())) throw new ServiceException(400, "请选择确认、上桌或取消批次");
        batches.advance(orders.selectById(orderId), batchId, req.getTargetState(), req.getExpectedVersion(), getLoginUserId(), req.getReason());
        return success(true);
    }
}
