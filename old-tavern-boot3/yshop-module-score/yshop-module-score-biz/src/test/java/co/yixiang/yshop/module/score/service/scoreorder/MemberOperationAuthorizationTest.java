package co.yixiang.yshop.module.score.service.scoreorder;

import co.yixiang.yshop.module.member.controller.admin.operation.*;
import co.yixiang.yshop.module.member.service.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.score.controller.admin.scoreorder.OfflineRedemptionController;
import co.yixiang.yshop.module.score.dal.mysql.offline.OfflineRedemptionMapper;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberOperationAuthorizationTest {
    AnnotationConfigApplicationContext context;
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean(name="ss") Gate gate() { return new Gate(); }
        @Bean MemberOperationController members() { return new MemberOperationController(); }
        @Bean OfflineRedemptionController gifts() { return new OfflineRedemptionController(); }
        @Bean MemberOperationMapper operationMapper() { return mock(MemberOperationMapper.class); }
        @Bean MemberPointLogMapper pointMapper() { return mock(MemberPointLogMapper.class); }
        @Bean OfflineRedemptionMapper redemptionMapper() { return mock(OfflineRedemptionMapper.class); }
        @Bean ScoreProductMapper products() { return mock(ScoreProductMapper.class); }
    }
    public static class Gate {
        public boolean hasRole(String role) { return hasPermission("role:" + role); }
        public boolean hasPermission(String permission) {
            var auth=SecurityContextHolder.getContext().getAuthentication();
            return auth != null && auth.getAuthorities().stream().anyMatch(a -> permission.equals(a.getAuthority()));
        }
    }
    @BeforeEach void setup() {
        context=new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("memberOperationService",mock(MemberOperationService.class));
        context.getBeanFactory().registerSingleton("points",mock(MemberPointService.class));
        context.getBeanFactory().registerSingleton("redemptionService",mock(OfflineRedemptionService.class));
        context.register(Config.class); context.refresh();
    }
    @AfterEach void close() { SecurityContextHolder.clearContext(); context.close(); }
    void login(String... permissions) {
        var user=new co.yixiang.yshop.framework.security.core.LoginUser().setId(9L).setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,"",Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }
    @Test void ordinaryEmployeeCannotGrantRedeemRevokeOrChangeGiftStock() {
        login("member:user:query","member:user:update");
        var members=context.getBean(MemberOperationController.class); var gifts=context.getBean(OfflineRedemptionController.class);
        assertThrows(AccessDeniedException.class,()->members.submit(new MemberOperationReqVO()));
        assertThrows(AccessDeniedException.class,()->members.revoke(null));
        assertThrows(AccessDeniedException.class,()->members.refund(null));
        assertThrows(AccessDeniedException.class,()->gifts.redeem(null));
        assertThrows(AccessDeniedException.class,()->gifts.saveGift(null));
        verifyNoInteractions(context.getBean(MemberOperationService.class),context.getBean(OfflineRedemptionService.class));
    }
    @Test void grantAndRedemptionDoNotImplicitlyAuthorizeReversal() {
        login("member:operation:create","member:point:redeem");
        assertDoesNotThrow(()->context.getBean(MemberOperationController.class).submit(new MemberOperationReqVO()));
        var req=new OfflineRedemptionController.Redeem("request_1",1L,2L,1,"本人兑换",true);
        assertDoesNotThrow(()->context.getBean(OfflineRedemptionController.class).redeem(req));
        assertThrows(AccessDeniedException.class,()->context.getBean(OfflineRedemptionController.class).cancel(null));
        assertThrows(AccessDeniedException.class,()->context.getBean(MemberOperationController.class).revoke(null));
    }
    @Test void legacyOnlineRedemptionAndUntrackedGiftWritesAreRejected() {
        var legacy = new co.yixiang.yshop.module.score.controller.app.order.AppScoreOrderController(mock(AppScoreOrderService.class));
        assertThrows(RuntimeException.class, () -> legacy.submit(null));
        var products = new co.yixiang.yshop.module.score.controller.admin.scoreproduct.ScoreProductController();
        assertThrows(RuntimeException.class, () -> products.createProduct(null));
        assertThrows(RuntimeException.class, () -> products.updateProduct(null));
        var orders = new co.yixiang.yshop.module.score.controller.admin.scoreorder.ScoreOrderController();
        assertThrows(RuntimeException.class, () -> orders.deleteOrder(1L));
    }
    @Test void onlyAdministratorCanConfirmHistoricalExpiry() {
        var controller = context.getBean(MemberOperationController.class);
        var request = new MemberOperationController.PointExpiry(1L, 2L, java.time.LocalDateTime.now().plusDays(10), "逐笔确认");
        login("member:operation:create", "member:point:revoke", "role:manager");
        assertThrows(AccessDeniedException.class, () -> controller.setPointExpiry(request));
        assertThrows(AccessDeniedException.class, () -> controller.preparePointHistory(1L));
        verifyNoInteractions(context.getBean(MemberPointService.class));
        login("role:super_admin");
        assertDoesNotThrow(() -> controller.setPointExpiry(request));
        assertDoesNotThrow(() -> controller.preparePointHistory(1L));
        verify(context.getBean(MemberPointService.class)).setExpiry(eq(1L), eq(2L), eq(request.expireTime()), eq("逐笔确认"), eq(9L));
    }
}
