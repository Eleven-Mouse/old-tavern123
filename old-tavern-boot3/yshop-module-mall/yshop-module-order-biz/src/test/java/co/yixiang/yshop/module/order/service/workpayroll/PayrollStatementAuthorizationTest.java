package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.*;
import co.yixiang.yshop.module.order.controller.app.staff.StaffPayrollController;
import co.yixiang.yshop.module.order.service.attribution.AttributionReportService;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PayrollStatementAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss(){ return mock(SecurityFrameworkService.class); }
        @Bean PayrollStatementService service(){ return mock(PayrollStatementService.class); }
        @Bean WorkAttendanceService attendance(){ return mock(WorkAttendanceService.class); }
        @Bean WorkShiftService shifts(){ return mock(WorkShiftService.class); }
        @Bean WorkShiftController shiftApi(WorkShiftService s){ return new WorkShiftController(s); }
        @Bean AttributionReportService attribution(){ return mock(AttributionReportService.class); }
        @Bean PayrollStatementController admin(PayrollStatementService s){ return new PayrollStatementController(s); }
        @Bean StaffPayrollController staff(PayrollStatementService s,AttributionReportService a){ return new StaffPayrollController(s,a); }
    }
    @AfterEach void clear(){ SecurityContextHolder.clearContext(); }
    @Test void anonymousCannotReadOrWriteEvenIfPermissionResolverAllows(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(c.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var api=c.getBean(PayrollStatementController.class);
            assertThrows(AccessDeniedException.class,()->api.list(null)); assertThrows(AccessDeniedException.class,()->api.generate(null));
            assertThrows(AccessDeniedException.class,()->api.workspace(null));
            assertThrows(AccessDeniedException.class,()->api.approve(1L,null)); assertThrows(AccessDeniedException.class,()->api.pay(1L,null));
            assertThrows(AccessDeniedException.class,()->c.getBean(StaffPayrollController.class).list());
            verifyNoInteractions(c.getBean(PayrollStatementService.class));
        }
    }
    @Test void productionAndSalaryReadPermissionsCannotApproveOrPay(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            login(); var ss=c.getBean(SecurityFrameworkService.class); when(ss.hasPermission("order:production-cups:query")).thenReturn(true);
            var api=c.getBean(PayrollStatementController.class);
            assertThrows(AccessDeniedException.class,()->api.list(null));
            assertThrows(AccessDeniedException.class,()->api.workspace(null));
            when(ss.hasPermission("salary:report:query")).thenReturn(true); api.list(null);
            api.workspace("2026-09");
            assertThrows(AccessDeniedException.class,()->api.generate(null)); assertThrows(AccessDeniedException.class,()->api.approve(1L,null));
            assertThrows(AccessDeniedException.class,()->api.pay(1L,null)); assertThrows(AccessDeniedException.class,()->api.profile(null));
        }
    }
    @Test void ownQueryIsIndependentAndEmployeeIdentityComesFromService(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            login(); when(c.getBean(SecurityFrameworkService.class).hasPermission("salary:self:query")).thenReturn(true);
            var service=c.getBean(PayrollStatementService.class); when(service.employee()).thenReturn(3L); when(service.list(3L)).thenReturn(List.of());
            var api=c.getBean(StaffPayrollController.class); api.list(); api.detail(9L); verify(service).list(3L); verify(service).detail(9L,true);
            var query=new co.yixiang.yshop.module.order.controller.admin.attribution.AttributionQueryVO(); query.setEmployeeId(999L); api.performance(query);
            assertEquals(3L,query.getEmployeeId());
            assertThrows(AccessDeniedException.class,()->c.getBean(PayrollStatementController.class).list(null));
        }
    }
    @Test void realtimeShiftNeedsAttendanceManagementNotSalaryReadPermission(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            login(); var ss=c.getBean(SecurityFrameworkService.class); var api=c.getBean(WorkShiftController.class);
            when(ss.hasPermission("salary:report:query")).thenReturn(true);
            assertThrows(AccessDeniedException.class,()->api.active());
            assertThrows(AccessDeniedException.class,()->api.start(new WorkShiftController.Start(3L,"request")));
            assertThrows(AccessDeniedException.class,()->api.finish(1L,new WorkShiftController.Finish(0)));
            when(ss.hasPermission("salary:attendance:manage")).thenReturn(true); api.active();
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            assertThrows(AccessDeniedException.class,()->api.active());
            verify(c.getBean(WorkShiftService.class)).active();
            verifyNoMoreInteractions(c.getBean(WorkShiftService.class));
        }
    }
    private void login(){ SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of())); }
}
