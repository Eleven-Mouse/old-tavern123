package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.production.StaffProductionController;
import co.yixiang.yshop.module.order.controller.app.production.ProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.ServingRequest;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class StaffProductionAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffProductionController controller(DineProductionService service) {
            return new StaffProductionController(service);
        }
    }

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("service", mock(DineProductionService.class));
        context.register(Config.class);
        context.refresh();
        return context;
    }

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test
    void anonymousRequestNeverCallsPermissionCacheWithNullUser() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                    "test", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            var controller = context.getBean(StaffProductionController.class);
            assertThrows(AccessDeniedException.class, () -> controller.progress(1L));
            verifyNoInteractions(context.getBean(SecurityFrameworkService.class), context.getBean(DineProductionService.class));
        }
    }

    @Test
    void authenticatedRequestStillRequiresQueryPermission() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "staff", "", AuthorityUtils.NO_AUTHORITIES));
            var controller = context.getBean(StaffProductionController.class);
            var permissions = context.getBean(SecurityFrameworkService.class);
            assertThrows(AccessDeniedException.class, () -> controller.progress(1L));
            verifyNoInteractions(context.getBean(DineProductionService.class));
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            controller.progress(1L);
            verify(context.getBean(DineProductionService.class)).progress(1L);
        }
    }
    @Test
    void servePermissionAloneCannotOperateProduction() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "waiter", "", AuthorityUtils.NO_AUTHORITIES));
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:serve")).thenReturn(true);
            var request = new ProductionRequest();
            request.setItemId(1L);
            request.setAction("READY");
            request.setQuantity(1);
            request.setExpectedVersion(1);
            request.setRequestId("ready-123");
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(StaffProductionController.class).produce(1L, request));
            verifyNoInteractions(context.getBean(DineProductionService.class));
        }
    }

    @Test
    void waiterCanAdjustWithEditPermissionWithoutProductionPermission() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "waiter", "", AuthorityUtils.NO_AUTHORITIES));
            var permissions = context.getBean(SecurityFrameworkService.class);
            var request = new co.yixiang.yshop.module.order.controller.app.production.ItemAdjustmentRequest();
            request.setOp("REMARK");
            var controller = context.getBean(StaffProductionController.class);
            assertThrows(AccessDeniedException.class, () -> controller.adjust(1L, request));
            when(permissions.hasPermission("order:dine-order:edit")).thenReturn(true);
            controller.adjust(1L, request);
            verify(context.getBean(DineProductionService.class)).adjust(eq(1L), isNull(), eq(request));
        }
    }

    @Test
    void confirmationRequiresProductionPermission() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "waiter", "", AuthorityUtils.NO_AUTHORITIES));
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:serve")).thenReturn(true);
            when(permissions.hasPermission("order:dine-order:operate")).thenReturn(true);
            var req = new DineOrderStateReqVO(); req.setTargetState(20);
            var controller = context.getBean(StaffProductionController.class);
            assertThrows(AccessDeniedException.class, () -> controller.state(1L, req));
            when(permissions.hasPermission("order:dine-order:production")).thenReturn(true);
            controller.state(1L, req);
            verify(context.getBean(DineProductionService.class)).advance(eq(1L), isNull(), eq(req));
        }
    }

    @Test
    void queryPermissionAloneCannotServe() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "viewer", "", AuthorityUtils.NO_AUTHORITIES));
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(StaffProductionController.class).serveItem(1L, new ServingRequest()));
            verifyNoInteractions(context.getBean(DineProductionService.class));
        }
    }

}
