package co.yixiang.yshop.module.system.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.system.controller.admin.auth.vo.AuthLoginRespVO;
import co.yixiang.yshop.module.system.controller.app.staff.vo.AppStaffLoginReqVO;
import co.yixiang.yshop.module.system.service.auth.StaffAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

/** 员工端登录；签发 ADMIN 类型 Token，用于隔离顾客与员工实时事件。 */
@Tag(name = "员工端 - 认证")
@RestController
@RequestMapping("/staff/auth")
@Validated
public class StaffAuthController {

    @Resource
    private StaffAuthService staffAuthService;

    @PostMapping("/login")
    @PermitAll
    @Operation(summary = "员工账号密码登录")
    public CommonResult<AuthLoginRespVO> login(@RequestBody @Valid AppStaffLoginReqVO reqVO) {
        return success(staffAuthService.login(reqVO));
    }

}
