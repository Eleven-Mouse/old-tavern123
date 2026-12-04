package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MemberTagAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean(name = "ss") SecurityFrameworkService security() { return mock(SecurityFrameworkService.class); }
        @Bean MemberTagController controller() { return new MemberTagController(); }
    }

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("catalog", mock(MemberTagCatalogService.class));
        context.register(Config.class); context.refresh();
        return context;
    }

    @Test void staffWithTagPermissionStillCannotMaintainOrBindTags() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("staff", "", "ROLE_STAFF"));
            var security = context.getBean(SecurityFrameworkService.class);
            when(security.hasPermission(anyString())).thenReturn(true);
            when(security.hasAnyRoles("super_admin", "manager")).thenReturn(false);
            var controller = context.getBean(MemberTagController.class);
            assertThrows(AccessDeniedException.class, () -> controller.save(new MemberTagController.Save(null, "常客", false, true, 0)));
            assertThrows(AccessDeniedException.class, () -> controller.bind(new MemberTagController.Bind(1L, 0, "tag_auth_1", List.of(1L), Map.of(1L, 0))));
            verifyNoInteractions(context.getBean(MemberTagCatalogService.class));
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test void managerRequiresSeparateMaintenanceAndBindingPermissions() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("manager", "", "ROLE_MANAGER"));
            var security = context.getBean(SecurityFrameworkService.class);
            when(security.hasAnyRoles("super_admin", "manager")).thenReturn(true);
            when(security.hasPermission("member:tag:manage")).thenReturn(false);
            when(security.hasPermission("member:tag:set")).thenReturn(true);
            var controller = context.getBean(MemberTagController.class);
            assertThrows(AccessDeniedException.class, () -> controller.save(new MemberTagController.Save(null, "常客", false, true, 0)));
            var bind = new MemberTagController.Bind(1L, 0, "tag_auth_2", List.of(1L), Map.of(1L, 0));
            controller.bind(bind);
            verify(context.getBean(MemberTagCatalogService.class)).bind(eq(bind), nullable(Long.class));
        } finally { SecurityContextHolder.clearContext(); }
    }
}
