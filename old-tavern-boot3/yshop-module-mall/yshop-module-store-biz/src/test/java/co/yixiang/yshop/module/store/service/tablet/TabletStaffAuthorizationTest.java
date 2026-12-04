package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.store.controller.admin.tablet.TabletStaffController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class TabletStaffAuthorizationTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean TabletSnapshotService snapshots() { return mock(TabletSnapshotService.class); }
        @Bean TabletStoreScope scope() { return mock(TabletStoreScope.class); }
        @Bean TabletStaffController controller(TabletSnapshotService snapshots, TabletStoreScope scope) { return new TabletStaffController(snapshots, scope); }
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void overviewRequiresPermissionsButNoStaffShopBinding() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var user = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue()).setShopId(0L);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, "", AuthorityUtils.NO_AUTHORITIES));
            var controller = context.getBean(TabletStaffController.class);
            var permissions = context.getBean(SecurityFrameworkService.class);
            var snapshots = context.getBean(TabletSnapshotService.class);
            when(context.getBean(TabletStoreScope.class).tableShopId()).thenReturn(4L);
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            when(permissions.hasPermission("order:dine-order:query-all")).thenReturn(true);
            assertThrows(AccessDeniedException.class, controller::overview);
            verifyNoInteractions(snapshots);
            when(permissions.hasPermission("order:dine-order:production")).thenReturn(true);
            controller.overview();
            verify(snapshots).snapshotForShop(4L);
        }
    }
}
