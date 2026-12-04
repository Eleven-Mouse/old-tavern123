package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import org.springframework.security.access.prepost.PreAuthorize;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderConfirmPaymentReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderItemOpReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineDrinkBenefitRedeemReqVO;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.service.dineorder.DineOrderService;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderService;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderAccessService;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineTableOverviewService;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffMemberOrderReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffBindMemberReqVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "员工 APP - 堂食订单操作")
@RestController
@RequestMapping("/staff/dine-order")
public class StaffDineOrderController {
    @Resource private DineOrderService dineOrderService;
    @Resource private StaffDineOrderService staffDineOrderService;
    @Resource private StaffDineOrderAccessService access;
    @Resource private SecurityFrameworkService permissions;
    @Resource private StaffDineTableOverviewService overviewService;
    @GetMapping("/permissions") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Boolean>> permissions() {
        access.requireStaff();
        Map<String, Boolean> result = new java.util.LinkedHashMap<>();
        result.put("advance", permissions.hasPermission("order:dine-order:operate") || permissions.hasPermission("order:dine-order:serve"));
        result.put("addItems", permissions.hasPermission("order:dine-order:add-items"));
        result.put("edit", permissions.hasPermission("order:dine-order:edit"));
        result.put("tableOp", permissions.hasPermission("order:dine-order:table-op"));
        result.put("giftRequest", permissions.hasPermission("order:dine-order:gift-request"));
        result.put("giftApprove", permissions.hasPermission("order:dine-order:gift-approve"));
        result.put("refund", permissions.hasPermission("order:dine-order:refund"));
        result.put("create", permissions.hasPermission("order:dine-order:create"));
        result.put("operate", permissions.hasPermission("order:dine-order:operate"));
        result.put("settle", permissions.hasPermission("order:dine-order:settle"));
        result.put("production", permissions.hasPermission("order:dine-order:production"));
        result.put("viewAll", access.canReadAll());
        return success(result);
    }
    @PostMapping("/{id}/bind-member") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Map<String, Object>> bindMember(@PathVariable Long id, @Valid @RequestBody StaffBindMemberReqVO reqVO) {
        access.requireOrder(id);
        return success(staffDineOrderService.bindMember(id, getLoginUserId(), reqVO));
    }
    @PostMapping("/submit-with-member") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> submitWithMember(@Valid @RequestBody StaffMemberOrderReqVO reqVO) {
        access.requireSubmission(reqVO.getTableId(), false);
        return success(staffDineOrderService.createWithMember(getLoginUserId(), reqVO, false));
    }
    @PostMapping("/add-items-with-member") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:add-items')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> addItemsWithMember(@Valid @RequestBody StaffMemberOrderReqVO reqVO) {
        access.requireSubmission(reqVO.getTableId(), true);
        return success(staffDineOrderService.createWithMember(getLoginUserId(), reqVO, true));
    }
    @PostMapping("/submit") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:create')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> submit(@Valid @RequestBody AppOrderParam reqVO) {
        access.requireSubmission(reqVO.getTableId(), false);
        return success(staffDineOrderService.submit(getLoginUserId(), reqVO));
    }
    @PostMapping("/add-items") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:add-items')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Map<String, Object>> addItems(@Valid @RequestBody AppOrderParam reqVO) {
        access.requireSubmission(reqVO.getTableId(), true);
        return success(staffDineOrderService.addItems(getLoginUserId(), reqVO));
    }
    @GetMapping("/summary") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Object>> summary() {
        access.requireStaff();
        return success(staffDineOrderService.summary(getLoginUserId()));
    }
    @GetMapping("/{id}") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Object>> snapshot(@PathVariable("id") Long id) {
        access.requireOrder(id);
        return success(dineOrderService.getStaffSnapshot(id));
    }
    @GetMapping("/table/{tableId}") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Object>> tableSnapshot(@PathVariable Long tableId) {
        return success(Map.of("tableId", tableId, "orders", access.visibleActiveOrders(tableId).stream()
                .map(dineOrderService::getStaffSnapshot).toList()));
    }
    /** 聚合总览：一次请求返回权限位、整桌账单、订单（出品进度/赠饮/结账预览）与整桌结账信息，替代服务员端 N+1 拉取。 */
    @GetMapping("/table/{tableId}/overview") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Object>> overview(@PathVariable Long tableId) {
        return success(overviewService.overview(tableId));
    }
    @PostMapping("/{id}/state") @PreAuthorize("isAuthenticated() and ((#reqVO.targetState == 20 and @ss.hasPermission('order:dine-order:production')) or (#reqVO.targetState != 20 and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:serve') and (#reqVO.targetState == 50 or #reqVO.targetState == 60))))) and ((#reqVO.targetState != 30 and #reqVO.targetState != 40) or @ss.hasPermission('order:dine-order:production'))")
    public CommonResult<Boolean> state(@PathVariable("id") Long id, @Valid @RequestBody DineOrderStateReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.advanceState(id, getLoginUserId(), reqVO); return success(true);
    }
    @PostMapping("/{id}/item-op") @PreAuthorize("isAuthenticated() and (@ss.hasPermission('order:dine-order:operate') or (@ss.hasPermission('order:dine-order:edit') and (#reqVO.op.equalsIgnoreCase('EXCHANGE') or #reqVO.op.equalsIgnoreCase('REMARK'))) or (@ss.hasPermission('order:dine-order:gift-approve') and #reqVO.op.equalsIgnoreCase('GIFT')) or (@ss.hasPermission('order:dine-order:refund') and #reqVO.op.equalsIgnoreCase('REFUND')))")
    public CommonResult<Boolean> itemOp(@PathVariable("id") Long id, @Valid @RequestBody DineOrderItemOpReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.operateItem(id, getLoginUserId(), reqVO); return success(true);
    }
    @GetMapping("/{id}/drink-benefits") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<List<MemberDrinkBenefitApi.DrinkBenefit>> drinkBenefits(@PathVariable("id") Long id, @RequestParam Long itemId) {
        access.requireOrder(id);
        return success(dineOrderService.availableDrinkBenefits(id, itemId));
    }
    @PostMapping("/{id}/drink-benefit/redeem") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> redeemDrinkBenefit(@PathVariable("id") Long id, @Valid @RequestBody DineDrinkBenefitRedeemReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.redeemDrinkBenefit(id, getLoginUserId(), reqVO); return success(true);
    }
    @GetMapping("/{id}/settlement-preview") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<Map<String, Object>> preview(@PathVariable("id") Long id) {
        access.requireOrder(id);
        return success(dineOrderService.settlementPreview(id));
    }
    @PostMapping("/{id}/confirm-offline-payment") @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:settle')")
    public CommonResult<Boolean> confirmPayment(@PathVariable("id") Long id, @Valid @RequestBody DineOrderConfirmPaymentReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.confirmOfflinePayment(id, getLoginUserId(), reqVO); return success(true);
    }
}
