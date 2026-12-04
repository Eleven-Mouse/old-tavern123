package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.module.order.controller.admin.attribution.AttributionQueryVO;
import co.yixiang.yshop.module.order.controller.admin.attribution.MemberPerformanceController;
import co.yixiang.yshop.module.order.controller.app.staff.StaffMemberPerformanceController;
import co.yixiang.yshop.module.order.service.workpayroll.PayrollStatementService;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberPerformanceAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean MemberPerformanceReportService reports() { return mock(MemberPerformanceReportService.class); }
        @Bean PayrollStatementService payroll() { return mock(PayrollStatementService.class); }
        @Bean MemberPerformanceController admin(MemberPerformanceReportService r) { return new MemberPerformanceController(r, mock(CustomerOwnerApi.class), mock(StaffShopScope.class)); }
        @Bean StaffMemberPerformanceController staff(MemberPerformanceReportService r, PayrollStatementService p) { return new StaffMemberPerformanceController(r, p); }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void methodSecuritySeparatesAnonymousStaffAndAdmin() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var ss = context.getBean(SecurityFrameworkService.class);
            var staff = context.getBean(StaffMemberPerformanceController.class);
            var admin = context.getBean(MemberPerformanceController.class);
            var reports = context.getBean(MemberPerformanceReportService.class);
            var payroll = context.getBean(PayrollStatementService.class);
            var query = new AttributionQueryVO(); query.setEmployeeId(99L);
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test", "guest", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(ss.hasPermission(anyString())).thenReturn(true);
            assertThrows(AccessDeniedException.class, () -> staff.report(query));
            assertThrows(AccessDeniedException.class, () -> admin.report(query));
            reset(ss);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L), "", List.of()));
            when(ss.hasPermission("salary:self:query")).thenReturn(true); when(payroll.employee()).thenReturn(3L);
            staff.report(query); assertEquals(3L, query.getEmployeeId()); verify(reports).report(query);
            assertThrows(AccessDeniedException.class, () -> admin.report(new AttributionQueryVO()));
            when(ss.hasPermission("customer:attribution:query")).thenReturn(true);
            admin.report(new AttributionQueryVO());
        }
    }
    @Test void staffCannotSelectAnotherEmployeesReport() {
        var reports = mock(MemberPerformanceReportService.class);
        var payroll = mock(PayrollStatementService.class);
        when(payroll.employee()).thenReturn(3L);
        var query = new AttributionQueryVO(); query.setEmployeeId(99L);
        new StaffMemberPerformanceController(reports, payroll).report(query);
        assertEquals(3L, query.getEmployeeId());
        verify(reports).report(query);
        assertTrue(StaffMemberPerformanceController.class.getAnnotation(PreAuthorize.class).value().contains("salary:self:query"));
    }

    @Test void adminReportAndOwnerRequireSeparatePermissions() throws Exception {
        assertTrue(MemberPerformanceController.class.getMethod("report", AttributionQueryVO.class).getAnnotation(PreAuthorize.class).value().contains("customer:attribution:query"));
        assertTrue(MemberPerformanceController.class.getMethod("owner", Long.class).getAnnotation(PreAuthorize.class).value().contains("member:user:query"));
    }
}
