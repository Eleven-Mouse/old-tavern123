package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO;
import co.yixiang.yshop.module.order.service.dineorder.StaffWorkbenchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/staff/workbench")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
public class StaffWorkbenchController {
    private final StaffWorkbenchService service;

    @GetMapping("/summary")
    public CommonResult<Map<String, Object>> summary() { return success(service.summary()); }

    @GetMapping("/orders")
    public CommonResult<PageResult<StaffWorkbenchService.Order>> page(@Valid StaffWorkbenchPageReqVO req) {
        return success(service.page(req));
    }

    @GetMapping("/orders/{id}")
    public CommonResult<Map<String, Object>> detail(@PathVariable Long id) { return success(service.detail(id)); }
}
