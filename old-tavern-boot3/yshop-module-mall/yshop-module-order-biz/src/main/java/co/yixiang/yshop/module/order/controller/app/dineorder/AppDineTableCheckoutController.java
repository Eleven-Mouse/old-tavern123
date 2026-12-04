package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableCheckoutReqVO;
import co.yixiang.yshop.module.order.service.dineorder.DineTableCheckoutService;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dine-order/table-checkout")
@RequiredArgsConstructor
public class AppDineTableCheckoutController {
    private final DineTableCheckoutService checkout;

    @GetMapping("/preview") @PermitAll
    public CommonResult<Map<String, Object>> preview(@RequestParam Long tableId, @RequestParam String tableSessionToken) {
        return success(checkout.preview(tableId, tableSessionToken));
    }

    @PostMapping("/offline") @PermitAll
    public CommonResult<Map<String, Object>> offline(@Valid @RequestBody DineTableCheckoutReqVO req) { return success(checkout.offline(req)); }

    @PostMapping("/online") @PermitAll
    public CommonResult<Map<String, Object>> online(@Valid @RequestBody DineTableCheckoutReqVO req) { return success(checkout.online(req)); }

    @PostMapping("/reconcile") @PermitAll
    public CommonResult<Map<String, Object>> reconcile(@Valid @RequestBody DineTableCheckoutReqVO req) { return success(checkout.reconcile(req, false)); }

    @PostMapping("/switch-offline") @PermitAll
    public CommonResult<Map<String, Object>> switchOffline(@Valid @RequestBody DineTableCheckoutReqVO req) { return success(checkout.reconcile(req, true)); }

    @PostMapping("/cancel-offline") @PermitAll
    public CommonResult<Map<String, Object>> cancel(@Valid @RequestBody DineTableCheckoutReqVO req) { return success(checkout.cancelOffline(req)); }
}
