package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.staff.StaffDineOrderController;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.*;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffDineOrderAuthorizationTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean DineOrderService orders() { return mock(DineOrderService.class); }
        @Bean StaffDineOrderController controller(DineOrderService orders, StaffDineOrderService staff,
                                                  StaffDineOrderAccessService access, SecurityFrameworkService permissions) {
            var result = new StaffDineOrderController();
            ReflectionTestUtils.setField(result, "dineOrderService", orders);
            ReflectionTestUtils.setField(result, "staffDineOrderService", staff);
            ReflectionTestUtils.setField(result, "access", access);
            ReflectionTestUtils.setField(result, "permissions", permissions);
            return result;
        }
    }

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("staff", mock(StaffDineOrderService.class));
        context.getBeanFactory().registerSingleton("access", mock(StaffDineOrderAccessService.class));
        context.getBeanFactory().registerSingleton("overviewService", mock(StaffDineTableOverviewService.class));
        context.register(Config.class);
        context.refresh();
        return context;
    }

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    private void login() {
        var user = new LoginUser().setId(3L).setUserType(UserTypeEnum.ADMIN.getValue()).setShopId(1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", AuthorityUtils.NO_AUTHORITIES));
    }

    @Test
    void allLegacyEndpointsRejectAnonymousBeforePermissionLookup() {
        try (var context = context()) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                    "test", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            var controller = context.getBean(StaffDineOrderController.class);
            for (var call : endpoints()) assertThrows(AccessDeniedException.class, () -> call.accept(controller));
            verifyNoInteractions(context.getBean(SecurityFrameworkService.class), context.getBean(DineOrderService.class),
                    context.getBean(StaffDineOrderService.class), context.getBean(StaffDineOrderAccessService.class));
        }
    }

    @Test
    void queryOnlyRoleCannotSubmitAdjustProduceOrSettleThroughLegacyEndpoints() {
        try (var context = context()) {
            login();
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            var controller = context.getBean(StaffDineOrderController.class);
            controller.snapshot(10L);
            for (var call : writes()) assertThrows(AccessDeniedException.class, () -> call.accept(controller));
            verify(context.getBean(DineOrderService.class)).getStaffSnapshot(10L);
            verifyNoMoreInteractions(context.getBean(DineOrderService.class));
            verifyNoInteractions(context.getBean(StaffDineOrderService.class));
        }
    }

    @Test
    void createPermissionDoesNotPermitSettlementAndRequiresTableAccess() {
        try (var context = context()) {
            login();
            when(context.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:create")).thenReturn(true);
            var controller = context.getBean(StaffDineOrderController.class);
            var req = new AppOrderParam(); req.setTableId(5L);
            controller.submit(req);
            verify(context.getBean(StaffDineOrderAccessService.class)).requireSubmission(5L, false);
            verify(context.getBean(StaffDineOrderService.class)).submit(3L, req);
            assertThrows(AccessDeniedException.class, () -> controller.confirmPayment(10L, new DineOrderConfirmPaymentReqVO()));
        }
    }

    @Test
    void createPermissionCannotCallEitherAddEndpoint() {
        try (var context = context()) {
            login();
            when(context.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:create")).thenReturn(true);
            var controller = context.getBean(StaffDineOrderController.class);
            assertThrows(AccessDeniedException.class, () -> controller.addItems(new AppOrderParam()));
            assertThrows(AccessDeniedException.class, () -> controller.addItemsWithMember(new StaffMemberOrderReqVO()));
            verifyNoInteractions(context.getBean(StaffDineOrderService.class));
        }
    }

    @Test
    void oldWholeOrderProductionRequiresAdditionalProductionPermission() {
        try (var context = context()) {
            login();
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:operate")).thenReturn(true);
            var controller = context.getBean(StaffDineOrderController.class);
            var req = new DineOrderStateReqVO(); req.setTargetState(30);
            assertThrows(AccessDeniedException.class, () -> controller.state(10L, req));
            when(permissions.hasPermission("order:dine-order:production")).thenReturn(true);
            controller.state(10L, req);
            verify(context.getBean(StaffDineOrderAccessService.class)).requireOrder(10L);
            verify(context.getBean(DineOrderService.class)).advanceState(10L, 3L, req);
        }
    }

    @Test
    void confirmationRequiresProductionPermissionEvenForOperateRole() {
        try (var context = context()) {
            login();
            var permissions = context.getBean(SecurityFrameworkService.class);
            when(permissions.hasPermission("order:dine-order:serve")).thenReturn(true);
            when(permissions.hasPermission("order:dine-order:operate")).thenReturn(true);
            var controller = context.getBean(StaffDineOrderController.class);
            var req = new DineOrderStateReqVO(); req.setTargetState(20);
            assertThrows(AccessDeniedException.class, () -> controller.state(10L, req));
            when(permissions.hasPermission("order:dine-order:production")).thenReturn(true);
            controller.state(10L, req);
            verify(context.getBean(DineOrderService.class)).advanceState(10L, 3L, req);
        }
    }

    @Test
    void settlementPermissionChecksResourceBeforeCallingPaymentService() {
        try (var context = context()) {
            login();
            when(context.getBean(SecurityFrameworkService.class).hasPermission("order:dine-order:settle")).thenReturn(true);
            var access = context.getBean(StaffDineOrderAccessService.class);
            doThrow(new co.yixiang.yshop.framework.common.exception.ServiceException(403, "其他门店"))
                    .when(access).requireOrder(10L);
            var controller = context.getBean(StaffDineOrderController.class);
            assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class,
                    () -> controller.confirmPayment(10L, new DineOrderConfirmPaymentReqVO()));
            verifyNoInteractions(context.getBean(DineOrderService.class));
        }
    }

    private List<Consumer<StaffDineOrderController>> writes() {
        return List.of(c -> c.submit(new AppOrderParam()), c -> c.addItems(new AppOrderParam()),
                c -> c.submitWithMember(new StaffMemberOrderReqVO()), c -> c.addItemsWithMember(new StaffMemberOrderReqVO()),
                c -> c.bindMember(1L, new StaffBindMemberReqVO()), c -> c.state(1L, new DineOrderStateReqVO()),
                c -> c.itemOp(1L, new DineOrderItemOpReqVO()), c -> c.redeemDrinkBenefit(1L, new DineDrinkBenefitRedeemReqVO()),
                c -> c.confirmPayment(1L, new DineOrderConfirmPaymentReqVO()));
    }

    private List<Consumer<StaffDineOrderController>> endpoints() {
        var result = new java.util.ArrayList<>(writes());
        result.addAll(List.of(c -> c.snapshot(1L), c -> c.tableSnapshot(1L), c -> c.summary(),
                c -> c.preview(1L), c -> c.drinkBenefits(1L, 1L), c -> c.permissions()));
        return result;
    }
}
