package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/dine-order/table")
@RequiredArgsConstructor
public class StaffTableBillController {
    private final TableBillApi bills;
    private final StaffDineOrderAccessService access;

    @jakarta.annotation.Resource private co.yixiang.yshop.module.order.service.dineorder.StaffTableBillScope scope;

    @GetMapping("/{tableId}/bill")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<TableBillApi.Bill> bill(@PathVariable("tableId") Long tableId) {
        access.requireTable(tableId);
        return success(scope.filter(bills.getCurrentBill(tableId)));
    }
}
