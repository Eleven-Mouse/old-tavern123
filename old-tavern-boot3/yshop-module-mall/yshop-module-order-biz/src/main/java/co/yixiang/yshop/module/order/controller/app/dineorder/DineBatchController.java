package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.api.dineorder.TableBillV2Api;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.service.dineorder.DineBatchService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dine-order/v2")
@RequiredArgsConstructor
public class DineBatchController {
    private final DineBatchService batches;
    private final TableBillV2Api bills;
    private final TableRuntimeApi tables;
    private final co.yixiang.yshop.module.order.service.dineorder.DineTableCheckoutService checkout;

    @PostMapping("/submit-with-benefits") @PreAuthenticated
    public CommonResult<Map<String, Object>> submitWithBenefits(@RequestBody @Valid DineBenefitOrderReqVO req) {
        req.setOrderType("desk"); req.setPayType("offline"); req.setMobile(null);
        return success(batches.submit(getLoginUserId(), 0L, "member", req, null, req.getUseGift()));
    }

    @PostMapping("/benefit-preview") @PreAuthenticated
    public CommonResult<Map<String, Object>> benefitPreview(@RequestBody @Valid DineBenefitOrderReqVO req) {
        return success(batches.previewBenefits(getLoginUserId(), req));
    }

    @PostMapping("/submit") @PreAuthenticated
    public CommonResult<Map<String, Object>> submit(@RequestBody @Valid AppOrderParam req) {
        req.setOrderType("desk"); req.setPayType("offline"); req.setMobile(null);
        return success(batches.submit(getLoginUserId(), 0L, "member", req, null));
    }

    @PostMapping("/guest/submit") @PermitAll
    public CommonResult<Map<String, Object>> guest(@RequestBody @Valid AppOrderParam req) {
        req.setOrderType("desk"); req.setPayType("offline"); req.setMobile(null); req.setCouponId(null);
        Long member = getLoginUserId();
        return success(batches.submit(member == null ? 0L : member, 0L, "guest", req, null));
    }

    @GetMapping("/table-checkout/preview") @PermitAll @Transactional
    public CommonResult<Map<String, Object>> preview(@RequestParam Long tableId, @RequestParam String tableSessionToken) {
        var result = new LinkedHashMap<>(checkout.preview(tableId, tableSessionToken));
        result.put("batches", bills.getCurrentBill(tableId).batches());
        return success(result);
    }

    @GetMapping("/table-bill") @PermitAll @Transactional
    public CommonResult<TableBillV2Api.Bill> bill(@RequestParam Long tableId, @RequestParam String tableSessionToken) {
        // 结账清台会作废桌台令牌；校验与出账统一走令牌解析，避免在事务内 catch 内层事务标记回滚的异常。
        tables.lockTableGroup(tableId);
        return success(bills.getBillForToken(tableId, tableSessionToken));
    }
}
