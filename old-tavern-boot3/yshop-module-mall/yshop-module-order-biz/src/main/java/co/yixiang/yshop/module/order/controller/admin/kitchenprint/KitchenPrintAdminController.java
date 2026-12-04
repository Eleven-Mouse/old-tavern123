package co.yixiang.yshop.module.order.controller.admin.kitchenprint;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.service.dineorder.KitchenPrintTaskService;
import co.yixiang.yshop.module.order.service.dineorder.DineBatchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@ConditionalOnProperty(name = "yshop.kitchen-print.enabled", havingValue = "true")
@RequestMapping("/order/kitchen-print")
@RequiredArgsConstructor
public class KitchenPrintAdminController {
    private final KitchenPrintTaskService tasks;
    private final DineBatchService batches;

    @GetMapping("/page")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:kitchen-print:query')")
    public CommonResult<PageResult<KitchenPrintTaskService.TaskSummary>> page(
            @Valid PageParam page, @RequestParam(required = false) String state) {
        return success(tasks.page(page, state));
    }

    @PostMapping("/{id}/reprint")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:kitchen-print:reprint')")
    public CommonResult<Long> reprint(@PathVariable Long id, @Valid @RequestBody Reprint request) {
        return success(batches.reprintKitchenTask(id, getLoginUserId(), request.requestId(), request.reason()));
    }

    public record Reprint(@NotBlank String requestId, @NotBlank String reason) {}
}
