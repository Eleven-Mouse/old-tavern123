package co.yixiang.yshop.module.system.service.auth;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.util.monitor.TracerUtils;
import co.yixiang.yshop.framework.common.util.servlet.ServletUtils;
import co.yixiang.yshop.module.system.api.logger.dto.LoginLogCreateReqDTO;
import co.yixiang.yshop.module.system.controller.admin.auth.vo.AuthLoginRespVO;
import co.yixiang.yshop.module.system.controller.app.staff.vo.AppStaffLoginReqVO;
import co.yixiang.yshop.module.system.convert.auth.AuthConvert;
import co.yixiang.yshop.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import co.yixiang.yshop.module.system.enums.logger.LoginLogTypeEnum;
import co.yixiang.yshop.module.system.enums.logger.LoginResultEnum;
import co.yixiang.yshop.module.system.enums.oauth2.OAuth2ClientConstants;
import co.yixiang.yshop.module.system.service.logger.LoginLogService;
import co.yixiang.yshop.module.system.service.oauth2.OAuth2TokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

import static co.yixiang.yshop.framework.common.util.servlet.ServletUtils.getClientIP;

/**
 * 员工端的认证 Service 实现类
 *
 * 复用 {@link AdminAuthService#authenticate} 的账号校验与失败日志；
 * 签发 ADMIN 用户类型的 Token，使员工端可接收仅面向后台人员的实时事件。
 */
@Service
@Slf4j
public class StaffAuthServiceImpl implements StaffAuthService {

    @Resource
    private AdminAuthService adminAuthService;
    @Resource
    private OAuth2TokenService oauth2TokenService;
    @Resource
    private LoginLogService loginLogService;

    @Override
    public AuthLoginRespVO login(AppStaffLoginReqVO reqVO) {
        // 账号密码校验（含失败登录日志、禁用校验）
        var user = adminAuthService.authenticate(reqVO.getUsername(), reqVO.getPassword());
        // 员工是后台账号，不得伪装成顾客会员令牌。
        createLoginLog(user.getId(), reqVO.getUsername());
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.createAccessToken(user.getId(),
                UserTypeEnum.ADMIN.getValue(), OAuth2ClientConstants.CLIENT_ID_DEFAULT, null);
        return AuthConvert.INSTANCE.convert(accessTokenDO);
    }

    private void createLoginLog(Long userId, String username) {
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(LoginLogTypeEnum.LOGIN_USERNAME.getType());
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(UserTypeEnum.ADMIN.getValue());
        reqDTO.setUsername(username);
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(getClientIP());
        reqDTO.setResult(LoginResultEnum.SUCCESS.getResult());
        loginLogService.createLoginLog(reqDTO);
    }

}
