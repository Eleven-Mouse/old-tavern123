package co.yixiang.yshop.module.order.controller.admin.socialreward;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.*;
import co.yixiang.yshop.module.order.service.socialreward.SocialRewardService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController @RequestMapping("/order/social-reward") @RequiredArgsConstructor @Validated
public class SocialRewardController {
    private final SocialRewardService rewards;
    @GetMapping("/activities") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:activity')")
    public CommonResult<List<SocialRewardActivityDO>> activities(@RequestParam(required=false) @Positive Long shopId) { return success(rewards.activities(shopId,false)); }
    @PostMapping("/activities") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:activity')")
    public CommonResult<Long> save(@Valid @RequestBody ActivityRequest req) { return success(rewards.save(req)); }
    @GetMapping("/report") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:query')")
    public CommonResult<SocialRewardService.Report> report(@Valid Query query) { return success(rewards.report(query)); }
    @GetMapping("/submissions/{id}") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:query')")
    public CommonResult<SocialRewardService.Detail> detail(@PathVariable @Positive Long id,@RequestParam(required=false) @Positive Long shopId) { return success(rewards.detail(id,shopId,false)); }
    @PostMapping("/submissions/{id}/review") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:review')")
    public CommonResult<Boolean> review(@PathVariable @Positive Long id,@Valid @RequestBody ReviewRequest req) { rewards.review(id,req); return success(true); }
    @GetMapping("/export") @PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:export')")
    public void export(@Valid Query query,@RequestParam(defaultValue="summary") @Pattern(regexp="summary|detail") String view,HttpServletResponse response) throws IOException {
        var report = rewards.report(query);
        if ("detail".equals(view)) ExcelUtils.write(response,"社媒奖励明细.xlsx","提交审核",SocialRewardSubmissionDO.class,report.lines());
        else ExcelUtils.write(response,"社媒奖励汇总.xlsx","员工奖励",Summary.class,report.employees());
    }
}
