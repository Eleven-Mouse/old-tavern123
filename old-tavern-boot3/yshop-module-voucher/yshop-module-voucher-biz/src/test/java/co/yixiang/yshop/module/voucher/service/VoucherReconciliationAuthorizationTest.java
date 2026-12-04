package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.voucher.controller.admin.VoucherReconciliationController;
import co.yixiang.yshop.module.voucher.controller.vo.VoucherReconciliationQueryVO;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VoucherReconciliationAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean VoucherReconciliationService service() { return mock(VoucherReconciliationService.class); }
        @Bean VoucherReconciliationController controller(VoucherReconciliationService service) { return new VoucherReconciliationController(service); }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @BeforeEach void excelContext() {
        new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());
    }
    private void login() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of()));
    }
    @Test void anonymousIsDeniedEvenIfPermissionServiceAllows() {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(ctx.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var controller=ctx.getBean(VoucherReconciliationController.class);
            assertThrows(AccessDeniedException.class,()->controller.page(new VoucherReconciliationQueryVO()));
            assertThrows(AccessDeniedException.class,()->controller.export(new VoucherReconciliationQueryVO(),new MockHttpServletResponse()));
            verifyNoInteractions(ctx.getBean(VoucherReconciliationService.class));
        }
    }
    @Test void queryPermissionDoesNotGrantExport() {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            login();when(ctx.getBean(SecurityFrameworkService.class).hasPermission("voucher:query")).thenReturn(true);
            var controller=ctx.getBean(VoucherReconciliationController.class);var q=new VoucherReconciliationQueryVO();
            controller.page(q);verify(ctx.getBean(VoucherReconciliationService.class)).page(q);
            assertThrows(AccessDeniedException.class,()->controller.export(q,new MockHttpServletResponse()));
            verify(ctx.getBean(VoucherReconciliationService.class),never()).export(any());
        }
    }
    @Test void exportPermissionAllowsWorkbookOnly() throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            login();when(ctx.getBean(SecurityFrameworkService.class).hasPermission("voucher:export")).thenReturn(true);
            when(ctx.getBean(VoucherReconciliationService.class).export(any())).thenReturn(List.of());
            var controller=ctx.getBean(VoucherReconciliationController.class);var response=new MockHttpServletResponse();
            controller.export(new VoucherReconciliationQueryVO(),response);
            assertTrue(response.getContentAsByteArray().length>0);
            assertThrows(AccessDeniedException.class,()->controller.page(new VoucherReconciliationQueryVO()));
        }
    }
}
