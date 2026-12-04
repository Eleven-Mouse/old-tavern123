package co.yixiang.yshop.module.order.controller.admin.kitchenprint;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.KitchenPrintTaskDO;
import co.yixiang.yshop.module.order.service.dineorder.KitchenPrintTaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@ConditionalOnProperty(name = "yshop.kitchen-print.enabled", havingValue = "true")
@RequestMapping("/order/kitchen-print/worker")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and @ss.hasPermission('order:kitchen-print:worker')")
public class KitchenPrintWorkerController {
    private final KitchenPrintTaskService tasks;

    @PostMapping("/claim")
    public CommonResult<KitchenPrintTaskDO> claim() {
        return success(tasks.claim(getLoginUserId()));
    }

    @co.yixiang.yshop.framework.apilog.core.annotation.ApiAccessLog(requestEnable = false)
    @PostMapping("/{id}/report")
    public CommonResult<Boolean> report(@PathVariable Long id, @Valid @RequestBody Report request) {
        tasks.report(id, getLoginUserId(), request.token(), request.submitted());
        return success(true);
    }

    public record Report(@NotBlank String token, @NotNull Boolean submitted) {}
}
