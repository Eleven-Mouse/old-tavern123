package co.yixiang.yshop.module.store.controller.admin.tablet;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.store.service.tablet.TabletDeviceService;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import jakarta.annotation.security.PermitAll;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/tablet/v2/table-bill")
@RequiredArgsConstructor
public class TabletBatchBillController {
    private final TabletDeviceService devices;
    private final TableMapper tables;
    private final TableBillV2Api bills;

    @GetMapping @PermitAll
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommonResult<TableBillV2Api.Bill> bill(@RequestHeader("X-Tablet-Token") String token, @RequestParam Long tableId) {
        var device = devices.authenticate(token);
        var table = tables.selectById(tableId);
        if (table == null || !device.getShopId().equals(table.getShopId())) throw new ServiceException(404, "桌台不存在或不属于本设备门店");
        return success(bills.getCurrentBill(tableId));
    }
}
