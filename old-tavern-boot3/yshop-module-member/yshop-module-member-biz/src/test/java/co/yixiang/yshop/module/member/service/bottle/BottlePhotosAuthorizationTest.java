package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.framework.security.core.aop.PreAuthenticatedAspect;
import co.yixiang.yshop.module.member.controller.admin.bottle.BottlePhotosController;
import co.yixiang.yshop.module.member.controller.app.bottle.AppBottlePhotosController;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BottlePhotosAuthorizationTest {
    @Configuration @EnableMethodSecurity @EnableAspectJAutoProxy
    static class Config {
        @Bean(name="ss") SecurityFrameworkService security() { return mock(SecurityFrameworkService.class); }
        @Bean BottlePhotosController admin() { return new BottlePhotosController(); }
        @Bean AppBottlePhotosController app() { return new AppBottlePhotosController(); }
        @Bean PreAuthenticatedAspect preAuthenticatedAspect() { return new PreAuthenticatedAspect(); }
    }
    @Test void adminRequiresRoleAndPermissionAndCustomerRequiresLogin() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            var service = mock(BottlePhotosService.class); ctx.getBeanFactory().registerSingleton("service", service);
            ctx.register(Config.class); ctx.refresh();
            assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class, () -> ctx.getBean(AppBottlePhotosController.class).ids(3L));
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("staff", "", "ROLE_STAFF"));
            var sec = ctx.getBean(SecurityFrameworkService.class); when(sec.hasPermission("member:bottle-storage:manage")).thenReturn(true); when(sec.hasAnyRoles("super_admin", "manager")).thenReturn(false);
            assertThrows(AccessDeniedException.class, () -> ctx.getBean(BottlePhotosController.class).list(14L, 3L));
            verifyNoInteractions(service);
        } finally { SecurityContextHolder.clearContext(); }
    }
}
