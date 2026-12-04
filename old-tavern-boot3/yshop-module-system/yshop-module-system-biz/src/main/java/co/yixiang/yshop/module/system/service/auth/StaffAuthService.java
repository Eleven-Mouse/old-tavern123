package co.yixiang.yshop.module.system.service.auth;

import co.yixiang.yshop.module.system.controller.admin.auth.vo.AuthLoginRespVO;
import co.yixiang.yshop.module.system.controller.app.staff.vo.AppStaffLoginReqVO;

import jakarta.validation.Valid;

/**
 * 员工端的认证 Service 接口
 *
 * 员工即后台 system_users 账号，签发 ADMIN 用户类型的 Token。
 */
public interface StaffAuthService {

    /**
     * 员工账号密码登录
     *
     * @param reqVO 登录信息
     * @return 登录结果
     */
    AuthLoginRespVO login(@Valid AppStaffLoginReqVO reqVO);

}
