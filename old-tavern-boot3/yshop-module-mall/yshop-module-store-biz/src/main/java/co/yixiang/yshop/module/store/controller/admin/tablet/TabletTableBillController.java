package co.yixiang.yshop.module.store.controller.admin.tablet;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.store.service.tablet.TabletTableBillService;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/tablet/table-bill")
@RequiredArgsConstructor
@Validated
public class TabletTableBillController {
    private final TabletTableBillService bills;

    @GetMapping @PermitAll
    public CommonResult<TableBillApi.Bill> bill(@RequestHeader("X-Tablet-Token") String token,
            @RequestParam("tableId") @Positive Long tableId) {
        return success(bills.read(token, tableId));
    }
}
