package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.service.dineorder.DineTableBillService;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dine-order/table-bill")
@RequiredArgsConstructor
@Validated
public class AppTableBillController {
    private final DineTableBillService bills;

    @GetMapping @PermitAll
    public CommonResult<TableBillApi.Bill> bill(@RequestParam("tableId") @Positive Long tableId,
            @RequestParam("tableSessionToken") @NotBlank String token) {
        return success(bills.getForGuest(tableId, token));
    }
}
