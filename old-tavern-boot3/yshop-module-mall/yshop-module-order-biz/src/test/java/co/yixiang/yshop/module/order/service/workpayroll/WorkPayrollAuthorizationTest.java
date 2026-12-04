package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.ss.usermodel.*;
import java.io.ByteArrayInputStream;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkPayrollAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean WorkAttendanceService attendance() { return mock(WorkAttendanceService.class); }
        @Bean WorkPayrollReportService reports() { return mock(WorkPayrollReportService.class); }
        @Bean WorkPayrollController controller(WorkAttendanceService a, WorkPayrollReportService r) { return new WorkPayrollController(a,r); }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void login() { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of())); }
    @Test void anonymousCannotUseAnyNewEndpointEvenWhenPermissionServiceAllows() {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(c.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true); var api=c.getBean(WorkPayrollController.class);
            assertThrows(AccessDeniedException.class,()->api.report(new ReportQueryVO())); assertThrows(AccessDeniedException.class,()->api.activate(1L));
            assertThrows(AccessDeniedException.class,()->api.rates(1L)); assertThrows(AccessDeniedException.class,()->api.rate(null));
            assertThrows(AccessDeniedException.class,()->api.list(new ReportQueryVO())); assertThrows(AccessDeniedException.class,()->api.save(null));
            assertThrows(AccessDeniedException.class,()->api.confirm(1L,null)); assertThrows(AccessDeniedException.class,()->api.history(1L,1L));
            assertThrows(AccessDeniedException.class,()->api.policy(1L)); assertThrows(AccessDeniedException.class,()->api.export(new ReportQueryVO(),"daily",new MockHttpServletResponse()));
            verifyNoInteractions(c.getBean(WorkAttendanceService.class),c.getBean(WorkPayrollReportService.class));
        }
    }
    @Test void queryPermissionCannotManageAttendanceOrExport() {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            login(); when(c.getBean(SecurityFrameworkService.class).hasPermission("salary:report:query")).thenReturn(true);
            var api=c.getBean(WorkPayrollController.class); api.report(new ReportQueryVO());
            assertThrows(AccessDeniedException.class,()->api.activate(1L)); assertThrows(AccessDeniedException.class,()->api.save(null));
            assertThrows(AccessDeniedException.class,()->api.export(new ReportQueryVO(),"monthly",new MockHttpServletResponse()));
            verifyNoInteractions(c.getBean(WorkAttendanceService.class));
        }
    }
    @Test void realWorkbookKeepsUnknownBaseBlankAndExportsDailyOrMonthly() throws Exception {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());
            login(); when(c.getBean(SecurityFrameworkService.class).hasPermission("salary:report:export")).thenReturn(true);
            var e=new co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO(); var day=LocalDate.of(2026,10,21);
            e.setMakerId(3L);e.setQuantity(100);e.setUnitName("杯");e.setDayStart("06:00");e.setBusinessDate(day);e.setCompletedTime(day.atTime(20,0));
            var rows=WorkPayrollCalculator.daily(List.of(),List.of(e),day,day,day.atTime(6,0));
            when(c.getBean(WorkPayrollReportService.class).report(any())).thenReturn(new WorkPayrollReportService.Result(day,day,true,day.atTime(6,0),1L,rows,WorkPayrollCalculator.monthly(rows),0,0));
            for(String view:List.of("daily","monthly")) {
                var response=new MockHttpServletResponse(); c.getBean(WorkPayrollController.class).export(new ReportQueryVO(),view,response);
                try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                    var sheet=book.getSheetAt(0); assertEquals(1,sheet.getLastRowNum()); boolean checked=false;
                    for(int i=0;i<sheet.getRow(0).getLastCellNum();i++) if(sheet.getRow(0).getCell(i).getStringCellValue().equals("基础工资（缺工时为空）")) {
                        var value=sheet.getRow(1).getCell(i); assertTrue(value==null||value.getCellType()==CellType.BLANK); checked=true;
                    }
                    assertTrue(checked);
                }
            }
        }
    }
}
