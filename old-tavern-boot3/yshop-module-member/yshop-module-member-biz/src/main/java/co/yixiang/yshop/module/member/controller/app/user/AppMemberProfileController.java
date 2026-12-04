package co.yixiang.yshop.module.member.controller.app.user;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.apilog.core.annotation.ApiAccessLog;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.member.controller.app.auth.vo.AppWeixinMiniLoginVO;
import co.yixiang.yshop.module.member.controller.app.user.vo.*;
import co.yixiang.yshop.module.member.service.user.MemberProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/member/profile")
@RequiredArgsConstructor
public class AppMemberProfileController {
    private final MemberProfileService profiles;

    @PutMapping @PreAuthenticated
    @ApiAccessLog(requestEnable = false)
    public CommonResult<Boolean> update(@Valid @RequestBody AppMemberProfileReqVO req) {
        profiles.update(getLoginUserId(), req); return success(true);
    }
    @PostMapping("/bind-mobile") @PreAuthenticated
    @ApiAccessLog(requestEnable = false)
    public CommonResult<Boolean> bindMobile(@Valid @RequestBody AppMemberBindMobileReqVO req) {
        profiles.bindMobile(getLoginUserId(), req); return success(true);
    }
    @PostMapping("/bind-wechat") @PreAuthenticated
    @ApiAccessLog(requestEnable = false)
    public CommonResult<Boolean> bindWechat(@Valid @RequestBody AppWeixinMiniLoginVO req) {
        profiles.bindWechat(getLoginUserId(), req.getCode()); return success(true);
    }
}
