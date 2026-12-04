package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineCheckoutReqVO;
import co.yixiang.yshop.module.order.service.dineorder.DineCheckoutService;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.math.BigDecimal;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dine-order/checkout")
@RequiredArgsConstructor
public class AppDineCheckoutController {
    private final DineCheckoutService service;

    @GetMapping("/preview")
    @PermitAll
    public CommonResult<BigDecimal> preview(@RequestParam("orderId") String orderId,
                                             @RequestParam("tableId") Long tableId,
                                             @RequestParam("tableSessionToken") String tableSessionToken) {
        DineCheckoutReqVO req = new DineCheckoutReqVO();
        req.setOrderId(orderId);
        req.setTableId(tableId);
        req.setTableSessionToken(tableSessionToken);
        return success(service.previewAmount(req));
    }

    @PostMapping("/offline")
    @PermitAll
    public CommonResult<Boolean> offline(@Valid @RequestBody DineCheckoutReqVO req) {
        service.requestOffline(req);
        return success(true);
    }

    @PostMapping("/online")
    @PermitAll
    public CommonResult<Map<String, Object>> online(@Valid @RequestBody DineCheckoutReqVO req) {
        return success(service.startOnline(req));
    }

    @PostMapping("/online/reconcile")
    @PermitAll
    public CommonResult<Map<String, String>> reconcile(@Valid @RequestBody DineCheckoutReqVO req) {
        return success(service.reconcile(req, false));
    }

    @PostMapping("/online/switch-offline")
    @PermitAll
    public CommonResult<Map<String, String>> switchOffline(@Valid @RequestBody DineCheckoutReqVO req) {
        return success(service.reconcile(req, true));
    }
}
