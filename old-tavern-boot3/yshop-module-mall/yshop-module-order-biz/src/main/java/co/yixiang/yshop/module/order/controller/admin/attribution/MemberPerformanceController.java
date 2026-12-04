package co.yixiang.yshop.module.order.controller.admin.attribution;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.dal.mysql.attribution.MemberPerformanceQueryMapper;
import co.yixiang.yshop.module.order.service.attribution.MemberPerformanceReportService;
import co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/member-performance")
@RequiredArgsConstructor
@Validated
public class MemberPerformanceController {
    private final MemberPerformanceReportService reports;
    private final CustomerOwnerApi owners;
    private final StaffShopScope scope;
    public record OwnerView(boolean bound, String employeeName) {}
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('customer:attribution:query')")
    public CommonResult<List<MemberPerformanceQueryMapper.Row>> report(@Valid AttributionQueryVO query) {
        return success(reports.report(query));
    }
    @GetMapping("/owner")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('member:user:query')")
    @Transactional
    public CommonResult<OwnerView> owner(@RequestParam @jakarta.validation.constraints.Positive Long memberId) {
        Long shop = scope.resolve(null);
        var owner = owners.findOwner(memberId);
        if (owner == null || !shop.equals(owner.shopId())) return success(new OwnerView(false, null));
        return success(new OwnerView(true, owner.employeeName()));
    }
}
