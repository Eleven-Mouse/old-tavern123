package co.yixiang.yshop.module.order.service.socialreward;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardController;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardVO.*;
import co.yixiang.yshop.module.order.controller.app.staff.StaffSocialRewardController;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.SocialRewardSubmissionDO;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SocialRewardAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean SocialRewardService rewards() { return mock(SocialRewardService.class); }
        @Bean SocialRewardController admin(SocialRewardService r) { return new SocialRewardController(r); }
        @Bean StaffSocialRewardController staff(SocialRewardService r) { return new StaffSocialRewardController(r); }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void login() { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of())); }
    @Test void anonymousCannotAccessAnyEndpointEvenWithAllPermissions() {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(c.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var admin=c.getBean(SocialRewardController.class);var staff=c.getBean(StaffSocialRewardController.class);
            assertThrows(AccessDeniedException.class,()->admin.activities(1L));assertThrows(AccessDeniedException.class,()->admin.save(null));
            assertThrows(AccessDeniedException.class,()->admin.report(new Query()));assertThrows(AccessDeniedException.class,()->admin.detail(1L,1L));assertThrows(AccessDeniedException.class,()->admin.review(1L,null));assertThrows(AccessDeniedException.class,()->admin.export(new Query(),"summary",new MockHttpServletResponse()));
            assertThrows(AccessDeniedException.class,()->staff.activities(1L));assertThrows(AccessDeniedException.class,()->staff.upload(1L,null));assertThrows(AccessDeniedException.class,()->staff.submit(null));assertThrows(AccessDeniedException.class,()->staff.mine(new Query()));assertThrows(AccessDeniedException.class,()->staff.detail(1L,1L));
            verifyNoInteractions(c.getBean(SocialRewardService.class));
        }
    }
    @Test void querySubmitManageReviewAndExportAreSeparatePermissions() throws Exception {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            login();var ss=c.getBean(SecurityFrameworkService.class);var admin=c.getBean(SocialRewardController.class);var staff=c.getBean(StaffSocialRewardController.class);
            when(ss.hasPermission("social:reward:query")).thenReturn(true);admin.report(new Query());admin.detail(1L,null);
            assertThrows(AccessDeniedException.class,()->admin.save(null));assertThrows(AccessDeniedException.class,()->admin.review(1L,null));assertThrows(AccessDeniedException.class,()->admin.export(new Query(),"summary",new MockHttpServletResponse()));assertThrows(AccessDeniedException.class,()->staff.submit(null));
            when(ss.hasPermission("social:reward:submit")).thenReturn(true);staff.activities(null);staff.mine(new Query());staff.submit(null);assertThrows(AccessDeniedException.class,()->admin.activities(null));
            when(ss.hasPermission("social:reward:review")).thenReturn(true);admin.review(1L,new ReviewRequest(null,true,null));assertThrows(AccessDeniedException.class,()->admin.save(null));
            when(ss.hasPermission("social:reward:activity")).thenReturn(true);admin.activities(null);admin.save(null);
        }
    }
    @Test void realSummaryAndDetailExcelKeepSnapshotStatusAndExcludeFileSecrets() throws Exception {
        try(var c=new AnnotationConfigApplicationContext(Config.class)) {
            new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());
            login();when(c.getBean(SecurityFrameworkService.class).hasPermission("social:reward:export")).thenReturn(true);
            var row=new SocialRewardSubmissionDO();row.setId(1L);row.setEmployeeId(3L);row.setActivityTitle("活动");row.setRequirements("要求");row.setStatus(1);row.setRewardAmount(new BigDecimal("10.50"));row.setBusinessDate(LocalDate.of(2026,10,21));row.setContentHash("not-exported");
            var summary=new Summary();summary.setEmployeeId(3L);summary.setApprovedCount(1);summary.setRewardAmount(row.getRewardAmount());
            when(c.getBean(SocialRewardService.class).report(any())).thenReturn(new SocialRewardService.Report(List.of(summary),List.of(row)));
            for(String view:List.of("summary","detail")) {
                var response=new MockHttpServletResponse();c.getBean(SocialRewardController.class).export(new Query(),view,response);
                try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                    var sheet=book.getSheetAt(0);assertEquals(1,sheet.getLastRowNum());boolean amount=false;
                    for(var cell:sheet.getRow(0)) {String title=cell.getStringCellValue();assertFalse(title.contains("hash")||title.contains("URL"));if(title.contains("金额")||title.contains("奖励（元）")){amount=true;assertEquals(10.5,sheet.getRow(1).getCell(cell.getColumnIndex()).getNumericCellValue());}}
                    assertTrue(amount);
                }
            }
        }
    }
}
