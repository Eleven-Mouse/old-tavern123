package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.member.controller.admin.bottle.BottleStorageController;
import co.yixiang.yshop.module.member.controller.app.bottle.AppBottleStorageController;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.security.core.LoginUser;
import org.springframework.mock.web.MockHttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BottleAuthorizationTest {
    @Configuration @EnableMethodSecurity @EnableAspectJAutoProxy
    static class Config {
        @Bean(name="ss") SecurityFrameworkService security() { return mock(SecurityFrameworkService.class); }
        @Bean BottleStorageController controller() { return new BottleStorageController(); }
        @Bean AppBottleStorageController appController() { return new AppBottleStorageController(); }
        @Bean co.yixiang.yshop.framework.security.core.aop.PreAuthenticatedAspect preAuthenticatedAspect() {
            return new co.yixiang.yshop.framework.security.core.aop.PreAuthenticatedAspect();
        }
    }
    @Test void bothPermissionAndManagerRoleAreRequired() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().registerSingleton("service", mock(BottleStorageService.class));
            ctx.register(Config.class); ctx.refresh();
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("test", "", "ROLE_USER"));
            var security = ctx.getBean(SecurityFrameworkService.class);
            var controller = ctx.getBean(BottleStorageController.class);
            when(security.hasPermission("member:bottle-storage:manage")).thenReturn(true);
            when(security.hasAnyRoles("super_admin", "manager")).thenReturn(false);
            assertThrows(AccessDeniedException.class, () -> controller.members("014"));
            when(security.hasPermission("member:bottle-storage:manage")).thenReturn(false);
            when(security.hasAnyRoles("super_admin", "manager")).thenReturn(true);
            assertThrows(AccessDeniedException.class, () -> controller.members("014"));
            verifyNoInteractions(ctx.getBean(BottleStorageService.class));
            when(security.hasPermission("member:bottle-storage:manage")).thenReturn(true);
            when(security.hasAnyRoles("super_admin", "manager")).thenReturn(true);
            controller.members("014");
            verify(ctx.getBean(BottleStorageService.class)).search("014");
        } finally { SecurityContextHolder.clearContext(); }
    }
    @Test void customerReadsUsingAuthenticatedIdentity() throws Exception {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            var service = mock(BottleStorageService.class);
            ctx.getBeanFactory().registerSingleton("service", service);
            ctx.register(Config.class); ctx.refresh();
            var controller = ctx.getBean(AppBottleStorageController.class);
            assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class,
                    () -> controller.page(new PageParam()));
            var user = new LoginUser(); user.setId(14L);
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(user, "", "ROLE_USER"));
            var page = new PageParam(); controller.page(page);
            verify(service).list(14L, page);
            var response = new MockHttpServletResponse(); controller.photo(42L, response);
            verify(service).photo(14L, 42L); assertEquals(404, response.getStatus());
        } finally { SecurityContextHolder.clearContext(); }
    }
}
