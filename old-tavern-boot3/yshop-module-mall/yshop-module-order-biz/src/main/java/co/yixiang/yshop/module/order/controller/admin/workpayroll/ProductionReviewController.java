package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.service.accounting.ProductionReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/production-review")
@RequiredArgsConstructor
@Validated
public class ProductionReviewController {
    private final ProductionReviewService service;

    public record Correction(@NotBlank @Size(max = 64) String requestId,
            @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String sourceVersion,
            @NotBlank @Size(max = 64) String unitName, @NotBlank @Size(max = 255) String reason) {}

    public record BatchItem(@NotNull @Positive Long eventId, @NotBlank @Size(max = 64) String requestId,
            @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String sourceVersion) {}
    public record BatchCorrection(@NotEmpty @Size(max = 100) List<@Valid BatchItem> items,
            @NotBlank @Size(max = 64) String unitName, @NotBlank @Size(max = 255) String reason) {}

    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:production-cups:query')")
    public CommonResult<List<ProductionReviewService.Row>> list(@Valid ReportQueryVO query, @RequestParam @Positive Long makerId) {
        return success(service.list(query, makerId));
    }

    @GetMapping("/details")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:production-cups:query')")
    public CommonResult<List<ProductionReviewService.Row>> details(@Valid ReportQueryVO query, @RequestParam @Positive Long makerId) {
        return success(service.details(query, makerId));
    }

    @PostMapping("/{eventId}/correct")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:production-cups:correct')")
    public CommonResult<Boolean> correct(@PathVariable @Positive Long eventId, @Valid @RequestBody Correction req) {
        service.correct(eventId, req); return success(true);
    }

    @PostMapping("/batch-correct")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:production-cups:correct')")
    public CommonResult<Boolean> batchCorrect(@Valid @RequestBody BatchCorrection req) {
        service.batchCorrect(req); return success(true);
    }
}
