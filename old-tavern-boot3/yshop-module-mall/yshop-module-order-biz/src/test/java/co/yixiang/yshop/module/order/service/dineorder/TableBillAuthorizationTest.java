package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.StaffTableBillController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TableBillAuthorizationTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffTableBillScope scope() { return mock(StaffTableBillScope.class); }
        @Bean TableBillApi bills() { return mock(TableBillApi.class); }
        @Bean StaffTableBillController controller(TableBillApi bills, StaffDineOrderAccessService access) {
            return new StaffTableBillController(bills, access);
        }
    }

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("access", mock(StaffDineOrderAccessService.class));
        context.register(Config.class); context.refresh(); return context;
    }

    private void login() {
        var user = new LoginUser().setId(3L).setUserType(UserTypeEnum.ADMIN.getValue()).setShopId(1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user,"",AuthorityUtils.NO_AUTHORITIES));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void anonymousCannotReadEvenIfPermissionServiceWouldAllow() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(context.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            assertThrows(AccessDeniedException.class, () -> context.getBean(StaffTableBillController.class).bill(5L));
            verifyNoInteractions(context.getBean(TableBillApi.class),context.getBean(StaffDineOrderAccessService.class));
        }
    }

    @Test void authenticatedStaffNeedsQueryPermission() {
        try (var context = context()) {
            login(); var controller = context.getBean(StaffTableBillController.class);
            assertThrows(AccessDeniedException.class, () -> controller.bill(5L));
            verifyNoInteractions(context.getBean(TableBillApi.class));
            when(context.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:query")).thenReturn(true);
            controller.bill(5L);
            var order = inOrder(context.getBean(StaffDineOrderAccessService.class),context.getBean(TableBillApi.class));
            order.verify(context.getBean(StaffDineOrderAccessService.class)).requireTable(5L);
            order.verify(context.getBean(TableBillApi.class)).getCurrentBill(5L);
        }
    }

    @Test void crossShopResourceDenialPreventsBillRead() {
        try (var context = context()) {
            login(); when(context.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:query")).thenReturn(true);
            doThrow(new ServiceException(403,"其他门店")).when(context.getBean(StaffDineOrderAccessService.class)).requireTable(6L);
            assertThrows(ServiceException.class, () -> context.getBean(StaffTableBillController.class).bill(6L));
            verifyNoInteractions(context.getBean(TableBillApi.class));
        }
    }
}
