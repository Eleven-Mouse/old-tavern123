package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.production.ProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.StaffTabletProductionController;
import co.yixiang.yshop.module.store.api.tablet.TabletDeviceAuthApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffTabletProductionAuthorizationTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffTabletProductionController controller(TabletDeviceAuthApi devices, DineProductionService service) {
            return new StaffTabletProductionController(devices, service);
        }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("devices", mock(TabletDeviceAuthApi.class));
        context.getBeanFactory().registerSingleton("service", mock(DineProductionService.class));
        context.register(Config.class); context.refresh();
        var user = new LoginUser(); user.setId(7L); user.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        return context;
    }
    @Test void productionPermissionIsRequiredBeforeDeviceCanAct() {
        try (var ctx = context()) {
            assertThrows(AccessDeniedException.class, () -> ctx.getBean(StaffTabletProductionController.class).produce(1L, "device", new ProductionRequest()));
            verifyNoInteractions(ctx.getBean(TabletDeviceAuthApi.class), ctx.getBean(DineProductionService.class));
        }
    }
    @Test void invalidDeviceNeverInvokesProduction() {
        try (var ctx = context()) {
            when(ctx.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:production")).thenReturn(true);
            when(ctx.getBean(TabletDeviceAuthApi.class).authenticate("bad")).thenThrow(new IllegalArgumentException("invalid"));
            assertThrows(IllegalArgumentException.class, () -> ctx.getBean(StaffTabletProductionController.class).produce(1L, "bad", new ProductionRequest()));
            verifyNoInteractions(ctx.getBean(DineProductionService.class));
        }
    }
    @Test void authenticatedEmployeeAndDeviceArePassedSeparately() {
        try (var ctx = context()) {
            when(ctx.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:production")).thenReturn(true);
            when(ctx.getBean(TabletDeviceAuthApi.class).authenticate("device")).thenReturn(2L);
            var req = new ProductionRequest();
            ctx.getBean(StaffTabletProductionController.class).produce(1L, "device", req);
            verify(ctx.getBean(DineProductionService.class)).produceFromTablet(1L, 7L, 2L, req);
        }
    }
}
