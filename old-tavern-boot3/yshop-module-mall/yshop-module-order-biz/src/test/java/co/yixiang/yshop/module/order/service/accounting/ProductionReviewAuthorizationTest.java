package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.ProductionReviewController;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductionReviewAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean ProductionReviewService service() { return mock(ProductionReviewService.class); }
        @Bean ProductionReviewController controller(ProductionReviewService service) { return new ProductionReviewController(service); }
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void queryAndCorrectionHaveSeparatePermissionsAndAnonymousIsDenied() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var security = context.getBean(SecurityFrameworkService.class); var controller = context.getBean(ProductionReviewController.class);
            var service = context.getBean(ProductionReviewService.class);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(8L).setUserType(2).setShopId(1L), "", List.of()));
            when(security.hasPermission("order:production-cups:query")).thenReturn(true);
            controller.list(new ReportQueryVO(), 3L); verify(service).list(any(ReportQueryVO.class), eq(3L));
            assertThrows(AccessDeniedException.class, () -> controller.correct(1L, null));
            when(security.hasPermission("order:production-cups:correct")).thenReturn(true);
            controller.correct(1L, null); verify(service).correct(1L, null);
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test", "guest", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            assertThrows(AccessDeniedException.class, () -> controller.list(new ReportQueryVO(), 3L));
            assertThrows(AccessDeniedException.class, () -> controller.correct(1L, null));
            verifyNoMoreInteractions(service);
        }
    }
}
