package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.production.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffTableProductionAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffTableProductionController controller(DineTableProductionService service) { return new StaffTableProductionController(service); }
    }

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("service", mock(DineTableProductionService.class));
        context.register(Config.class); context.refresh(); return context;
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void anonymousCannotQueryScopeWriteOrReadRequestResults() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            var controller = context.getBean(StaffTableProductionController.class);
            assertThrows(AccessDeniedException.class, () -> controller.context(1L));
            assertThrows(AccessDeniedException.class, () -> controller.progress(1L, new TableProductionRequest()));
            assertThrows(AccessDeniedException.class, () -> controller.result("request"));
            verifyNoInteractions(context.getBean(DineTableProductionService.class), context.getBean(SecurityFrameworkService.class));
        }
    }

    @Test void servingOrQueryPermissionDoesNotGrantProduction() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("waiter", "", AuthorityUtils.NO_AUTHORITIES));
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:serve")).thenReturn(true);
            when(permissions.hasPermission("order:dine-order:query-all")).thenReturn(true);
            var controller = context.getBean(StaffTableProductionController.class);
            assertThrows(AccessDeniedException.class, () -> controller.progress(1L, new TableProductionRequest()));
            assertThrows(AccessDeniedException.class, () -> controller.result("request"));
            when(permissions.hasPermission("order:dine-order:production")).thenReturn(true);
            controller.context(1L);
            verify(context.getBean(DineTableProductionService.class)).context(1L);
        }
    }
}
