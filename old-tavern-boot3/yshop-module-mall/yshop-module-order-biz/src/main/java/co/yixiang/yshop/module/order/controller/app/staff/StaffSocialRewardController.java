package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.*;
import co.yixiang.yshop.module.order.service.socialreward.SocialRewardService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController @RequestMapping("/staff/social-reward") @RequiredArgsConstructor @Validated
@PreAuthorize("isAuthenticated() and @ss.hasPermission('social:reward:submit')")
public class StaffSocialRewardController {
    private final SocialRewardService rewards;
    @GetMapping("/activities")
    public CommonResult<List<SocialRewardActivityDO>> activities(@RequestParam(required=false) @Positive Long shopId) { return success(rewards.activities(shopId,true)); }
    @PostMapping("/evidence")
    public CommonResult<SocialRewardService.Evidence> upload(@RequestParam(required=false) @Positive Long shopId,@RequestParam("file") MultipartFile file) throws Exception { return success(rewards.upload(shopId,file)); }
    @PostMapping("/submissions")
    public CommonResult<Long> submit(@Valid @RequestBody SubmitRequest req) { return success(rewards.submit(req)); }
    @GetMapping("/submissions")
    public CommonResult<List<SocialRewardSubmissionDO>> mine(@Valid Query query) { return success(rewards.list(query,true)); }
    @GetMapping("/submissions/{id}")
    public CommonResult<SocialRewardService.Detail> detail(@PathVariable @Positive Long id,@RequestParam(required=false) @Positive Long shopId) { return success(rewards.detail(id,shopId,true)); }
}
