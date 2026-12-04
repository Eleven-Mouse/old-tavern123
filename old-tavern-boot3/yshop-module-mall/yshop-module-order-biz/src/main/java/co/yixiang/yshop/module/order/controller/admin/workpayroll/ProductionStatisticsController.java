package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.service.accounting.ProductionStatisticsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/production-statistics")
@RequiredArgsConstructor
public class ProductionStatisticsController {
    private final ProductionStatisticsService service;
    @GetMapping @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:production-cups:query')")
    public CommonResult<ProductionStatisticsService.Result> report(@Valid ReportQueryVO query) { return success(service.report(query)); }
}
