package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.enums.DineOrderStateEnum;
import co.yixiang.yshop.module.order.service.dineorder.DineManageService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dine-order/manage")
public class DineManageController {
    @Resource private DineManageService service;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<PageResult<StoreOrderDO>> page(@Valid DineManageQueryVO q) { return success(service.page(q)); }

    @GetMapping("/dashboard")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<DineDashboardRespVO> dashboard() { return success(service.dashboard()); }

    @PostMapping("/v2/{id}/batch/{batchId}/state")
    @PreAuthorize("@ss.hasPermission('order:dine-order:operate') and @ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<Boolean> batchState(@PathVariable("id") Long id, @PathVariable("batchId") Long batchId,
            @Valid @RequestBody co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO req) {
        service.advanceBatch(id, batchId, getLoginUserId(), req); return success(true);
    }

    @GetMapping("/v2/{id}")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<Map<String, Object>> detailV2(@PathVariable("id") Long id) { return success(service.detailV2(id)); }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<Map<String, Object>> detail(@PathVariable("id") Long id) { return success(service.detail(id)); }

    @GetMapping("/logs")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query-all')")
    public CommonResult<PageResult<StoreOrderStatusDO>> logs(@Valid DineManageQueryVO q) { return success(service.logs(q)); }

    @PostMapping("/{id}/operation")
    @PreAuthorize("@ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> operate(@PathVariable("id") Long id, @Valid @RequestBody DineManageOperationVO req) {
        service.operate(id, getLoginUserId(), req);
        return success(true);
    }

    @GetMapping("/export")
    @PreAuthorize("@ss.hasPermission('order:dine-order:export') and @ss.hasPermission('order:dine-order:query-all')")
    public void export(@Valid DineManageQueryVO q, HttpServletResponse response) throws IOException {
        List<DineManageExcelVO> rows = service.export(q).stream().map(order -> {
            DineManageExcelVO row = new DineManageExcelVO();
            row.setOrderId(order.getOrderId()); row.setShopName(order.getShopName()); row.setTableCode(order.getTableCode());
            row.setState(Arrays.stream(DineOrderStateEnum.values()).filter(s -> s.getValue().equals(order.getOrderState()))
                    .map(DineOrderStateEnum::getDesc).findFirst().orElse("未知"));
            row.setTotalPrice(order.getTotalPrice()); row.setVoucherAmount(order.getVoucherAmount());
            row.setGiftAmount(order.getGiftAmount()); row.setPayable(DineManageService.payable(order));
            row.setPayType(order.getPayType());
            row.setCreateTime(order.getCreateTime());
            row.setPayTime(order.getPayOfflineTime() == null ? order.getPayTime() : order.getPayOfflineTime());
            return row;
        }).toList();
        ExcelUtils.write(response, "堂食订单.xlsx", "订单", DineManageExcelVO.class, rows);
    }
}
