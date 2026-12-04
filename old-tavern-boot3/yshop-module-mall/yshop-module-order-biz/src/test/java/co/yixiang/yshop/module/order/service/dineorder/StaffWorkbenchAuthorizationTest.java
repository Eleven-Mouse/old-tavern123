package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.staff.StaffWorkbenchController;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffWorkbenchAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffWorkbenchService service() { return mock(StaffWorkbenchService.class); }
        @Bean StaffWorkbenchController controller(StaffWorkbenchService service) { return new StaffWorkbenchController(service); }
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @Test void anonymousCannotReachAnyWorkbenchEndpointOrPermissionCache() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                    "test", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            var controller = context.getBean(StaffWorkbenchController.class);
            assertThrows(AccessDeniedException.class, controller::summary);
            assertThrows(AccessDeniedException.class, () -> controller.page(new StaffWorkbenchPageReqVO()));
            assertThrows(AccessDeniedException.class, () -> controller.detail(1L));
            verifyNoInteractions(context.getBean(StaffWorkbenchService.class), context.getBean(SecurityFrameworkService.class));
        }
    }

    @Test void everyEndpointRequiresQueryPermission() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "staff", "", AuthorityUtils.NO_AUTHORITIES));
            var controller = context.getBean(StaffWorkbenchController.class);
            var permissions = context.getBean(SecurityFrameworkService.class);
            var service = context.getBean(StaffWorkbenchService.class);
            var req = new StaffWorkbenchPageReqVO();
            assertThrows(AccessDeniedException.class, controller::summary);
            assertThrows(AccessDeniedException.class, () -> controller.page(req));
            assertThrows(AccessDeniedException.class, () -> controller.detail(1L));
            verifyNoInteractions(service);
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            controller.summary(); controller.page(req); controller.detail(1L);
            verify(service).summary(); verify(service).page(req); verify(service).detail(1L);
        }
    }
}
