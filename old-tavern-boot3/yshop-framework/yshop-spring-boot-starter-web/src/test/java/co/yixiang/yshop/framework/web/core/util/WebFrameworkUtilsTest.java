package co.yixiang.yshop.framework.web.core.util;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.web.config.WebProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebFrameworkUtilsTest {

    private final WebFrameworkUtils webFrameworkUtils = new WebFrameworkUtils(new WebProperties());

    @Test
    void getLoginUserType_shouldUseAdminTokenForStaffAppApi() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/app-api/staff/table/list");

        assertEquals(UserTypeEnum.ADMIN.getValue(), WebFrameworkUtils.getLoginUserType(request));
    }

    @Test
    void getLoginUserType_shouldKeepMemberTokenForOtherAppApi() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/app-api/member/auth/login");

        assertEquals(UserTypeEnum.MEMBER.getValue(), WebFrameworkUtils.getLoginUserType(request));
    }
}
