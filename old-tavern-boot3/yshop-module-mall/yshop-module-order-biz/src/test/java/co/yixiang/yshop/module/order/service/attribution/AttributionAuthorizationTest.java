package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.system.api.social.SocialClientApi;
import co.yixiang.yshop.module.order.controller.admin.attribution.*;
import co.yixiang.yshop.module.order.controller.app.staff.StaffCustomerAttributionController;
import co.yixiang.yshop.module.order.controller.app.dineorder.CustomerAttributionController;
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
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttributionAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss(){return mock(SecurityFrameworkService.class);}
        @Bean CustomerAttributionService attribution(){return mock(CustomerAttributionService.class);}
        @Bean AttributionReportService reports(){return mock(AttributionReportService.class);}
        @Bean SocialClientApi social(){return mock(SocialClientApi.class);}
        @Bean StaffCustomerAttributionController staff(CustomerAttributionService a,SocialClientApi s){return new StaffCustomerAttributionController(a,s);}
        @Bean CustomerAttributionController customer(CustomerAttributionService a){return new CustomerAttributionController(a);}
        @Bean CustomerAttributionReportController report(AttributionReportService r){return new CustomerAttributionReportController(r);}
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    private void login(){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of()));}
    @Test void anonymousCannotIssueBindReadOrExportEvenWhenPermissionsAllow(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(c.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var staff=c.getBean(StaffCustomerAttributionController.class);var member=c.getBean(CustomerAttributionController.class);var report=c.getBean(CustomerAttributionReportController.class);
            assertThrows(AccessDeniedException.class,()->staff.issue(1L));assertThrows(AccessDeniedException.class,()->staff.code(null));
            assertThrows(AccessDeniedException.class,member::mine);assertThrows(AccessDeniedException.class,()->member.bind(null));assertThrows(AccessDeniedException.class,()->member.preview(null));
            assertThrows(AccessDeniedException.class,()->report.report(new AttributionQueryVO()));assertThrows(AccessDeniedException.class,()->report.export(new AttributionQueryVO(),"summary",new MockHttpServletResponse()));
            verifyNoInteractions(c.getBean(CustomerAttributionService.class),c.getBean(AttributionReportService.class),c.getBean(SocialClientApi.class));
        }
    }
    @Test void queryCannotInviteOrExportAndInvitationDoesNotGrantReportAccess(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            login();var ss=c.getBean(SecurityFrameworkService.class);when(ss.hasPermission("customer:attribution:query")).thenReturn(true);
            var reports=c.getBean(CustomerAttributionReportController.class);reports.report(new AttributionQueryVO());
            assertThrows(AccessDeniedException.class,()->reports.export(new AttributionQueryVO(),"detail",new MockHttpServletResponse()));
            assertThrows(AccessDeniedException.class,()->c.getBean(StaffCustomerAttributionController.class).issue(1L));
            when(ss.hasPermission("customer:attribution:query")).thenReturn(false);when(ss.hasPermission("customer:attribution:invite")).thenReturn(true);
            c.getBean(StaffCustomerAttributionController.class).issue(1L);assertThrows(AccessDeniedException.class,()->reports.report(new AttributionQueryVO()));
        }
    }
    @Test void miniappCodeUsesValidatedOpaqueTokenAndCorrectNewPage(){
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            login();when(c.getBean(SecurityFrameworkService.class).hasPermission("customer:attribution:invite")).thenReturn(true);
            var api=c.getBean(SocialClientApi.class);when(api.getWxMaCodeUnlimitedBytes(eq(1),eq("i=abcdefghijklmnopqrst"),eq("pages-user/attribution/index"),any())).thenReturn(new byte[]{1,2,3});
            assertEquals("AQID",c.getBean(StaffCustomerAttributionController.class).code(new StaffCustomerAttributionController.CodeRequest("abcdefghijklmnopqrst")).getData());
            verify(c.getBean(CustomerAttributionService.class)).validateIssuedToken("abcdefghijklmnopqrst");
        }
    }
    @Test void actualDetailWorkbookKeepsLongOrderNumberTextAndDoesNotExposeRawMemberId() throws Exception{
        try(var c=new AnnotationConfigApplicationContext(Config.class)){
            new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());
            login();when(c.getBean(SecurityFrameworkService.class).hasPermission("customer:attribution:export")).thenReturn(true);
            var line=new AttributionSaleVO();line.setOrderNo("000123456789012345678901");line.setEmployeeId(3L);line.setMemberReference("C1");line.setBusinessDate(LocalDate.of(2026,10,21));line.setBoundDate(LocalDate.of(2026,10,20));line.setRepeatPurchase(true);
            var day=LocalDate.of(2026,10,21);when(c.getBean(AttributionReportService.class).report(any())).thenReturn(new AttributionReportService.Result(1L,day,day,List.of(AttributionReportService.summarize(3L,0,List.of(line))),List.of(line)));
            for(String view:List.of("summary","detail")){
                var response=new MockHttpServletResponse();c.getBean(CustomerAttributionReportController.class).export(new AttributionQueryVO(),view,response);
                try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))){var sheet=book.getSheetAt(0);assertEquals(1,sheet.getLastRowNum());
                    for(int i=0;i<sheet.getRow(0).getLastCellNum();i++){String title=sheet.getRow(0).getCell(i).getStringCellValue();assertNotEquals("会员ID",title);if(title.equals("业务订单号"))assertEquals(line.getOrderNo(),sheet.getRow(1).getCell(i).getStringCellValue());}
                }
            }
        }
    }
}
