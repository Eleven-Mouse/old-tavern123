package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineOrderPageReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderConfirmPaymentReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableSettlementReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.service.dineorder.DineOrderService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 堂食订单")
@RestController
@RequestMapping("/dine-order")
public class DineOrderController {
    @Resource private DineOrderService dineOrderService;
    @Resource private co.yixiang.yshop.module.order.service.dineorder.DineTableCheckoutService tableCheckout;
    @Resource private co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderAccessService access;
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<PageResult<StoreOrderDO>> page(@Valid DineOrderPageReqVO reqVO) { return success(dineOrderService.getPage(reqVO)); }
    @GetMapping("/{id}/operation-log") @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<List<StoreOrderStatusDO>> operationLog(@PathVariable("id") Long id) { access.requireOrder(id); return success(dineOrderService.getOperationLogs(id)); }
    @PostMapping("/{id}/state") @PreAuthorize("@ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> advanceState(@PathVariable("id") Long id, @Valid @RequestBody DineOrderStateReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.advanceState(id, getLoginUserId(), reqVO); return success(true);
    }
    @PostMapping("/{id}/confirm-offline-payment") @PreAuthorize("@ss.hasPermission('order:dine-order:settle')")
    public CommonResult<Boolean> confirmPayment(@PathVariable("id") Long id, @Valid @RequestBody DineOrderConfirmPaymentReqVO reqVO) {
        access.requireOrder(id);
        dineOrderService.confirmOfflinePayment(id, getLoginUserId(), reqVO); return success(true);
    }
    @GetMapping("/table/{tableId}/settlement-preview") @PreAuthorize("@ss.hasPermission('order:dine-order:settle')")
    public CommonResult<java.util.Map<String, Object>> tableSettlementPreview(@PathVariable Long tableId) {
        access.requireTable(tableId);
        return success(dineOrderService.tableSettlementPreview(tableId));
    }
    @PostMapping("/table/{tableId}/confirm-offline-payment") @PreAuthorize("@ss.hasPermission('order:dine-order:settle')")
    public CommonResult<Boolean> confirmTablePayment(@PathVariable Long tableId, @Valid @RequestBody DineTableSettlementReqVO reqVO) {
        access.requireTable(tableId);
        if (tableCheckout.confirmOfflineIfActive(tableId, getLoginUserId(), reqVO.getExpectedVersions())) return success(true);
        dineOrderService.confirmTableOfflinePayment(tableId, getLoginUserId(), reqVO); return success(true);
    }
}
